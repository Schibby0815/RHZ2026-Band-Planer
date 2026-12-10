package com.rhz2026bandplaner

import android.content.SharedPreferences
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FavoriteSaveCoordinator
import com.rhz2026bandplaner.data.FavoriteSaveRequest
import com.rhz2026bandplaner.data.FavoriteSaveResult
import com.rhz2026bandplaner.data.FestivalBand
import com.rhz2026bandplaner.data.FestivalRepositoryManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

    @Test
    fun enqueueAfterClose_isNeverSilentlyIgnoredAndReportsErrorImmediately() = runBlocking {
        val idA = "evt_rhz_2026_band_a_live_1"
        val idB = "evt_rhz_2026_band_b_live_1"
        val prefs = ThreadSafePrefs(
            initial = mapOf(FestivalRepositoryManager.getFavoriteKeyForYear(2026) to setOf(idA)),
        )
        val outcomes = Collections.synchronizedList(mutableListOf<FavoriteSaveResult>())
        var alarmCalls = 0

        val coordinator = FavoriteSaveCoordinator(
            scope = this,
            prefs = prefs,
            ioDispatcher = Dispatchers.IO,
            alarmReconciler = { _, _, _ -> alarmCalls++ },
            onResult = { outcomes.add(it) },
        )

        coordinator.close()
        coordinator.awaitIdle()

        coordinator.enqueueSave(
            year = 2026,
            visibleFavoriteIds = setOf(idA, idB),
            knownEventIds = setOf(idA, idB),
            bandsSnapshot = listOf(sampleBand(idA, "A", true), sampleBand(idB, "B", true)),
            isArchived = false,
        )

        assertEquals(1, outcomes.size)
        val failed = outcomes.single()
        assertFalse("Fehlgeschlagenes Einreihen darf nicht committed=true liefern", failed.committed)
        assertFalse(failed.skippedAsStale)
        assertFalse(failed.alarmReconciled)
        assertNotNull("Fehlermeldung muss gesetzt sein", failed.errorMessage)
        assertEquals(setOf(idA), failed.persistedFavoriteIds)
        assertEquals(0, alarmCalls)
    }

    @Test
    fun workerExceptions_doNotKillWorkerOrBlockAwaitIdle_andSubsequentSavesStillSucceed() = runBlocking {
        val idA = "evt_rhz_2026_band_a_live_1"
        val idB = "evt_rhz_2026_band_b_live_1"
        val prefs = ThreadSafePrefs()
        val outcomes = Collections.synchronizedList(mutableListOf<FavoriteSaveResult>())
        var callIndex = 0

        val coordinator = FavoriteSaveCoordinator(
            scope = this,
            prefs = prefs,
            ioDispatcher = Dispatchers.IO,
            saveAction = { p, year, favs, known ->
                callIndex++
                if (callIndex == 1) {
                    throw IllegalStateException("Simulierte IO-Ausnahme beim ersten Schreiben")
                }
                FestivalRepositoryManager.saveFavorites(p, year, favs, known)
            },
            alarmReconciler = { bandsSnapshot, _, _ ->
                if (bandsSnapshot.any { it.id == idA && it.isFavorite }) {
                    throw RuntimeException("Simulierte Alarm-Ausnahme")
                }
            },
            onResult = { outcomes.add(it) },
        )

        // 1. Save wirft Ausnahme in saveAction -> muss sauber gemeldet werden, Worker bleibt aktiv
        coordinator.enqueueSave(
            year = 2026,
            visibleFavoriteIds = setOf(idA),
            knownEventIds = setOf(idA, idB),
            bandsSnapshot = listOf(sampleBand(idA, "A", true), sampleBand(idB, "B", false)),
            isArchived = false,
        )

        // 2. Save committet erfolgreich, alarmReconciler wirft Ausnahme -> Commit bleibt erhalten, Worker bleibt aktiv
        coordinator.enqueueSave(
            year = 2026,
            visibleFavoriteIds = setOf(idA),
            knownEventIds = setOf(idA, idB),
            bandsSnapshot = listOf(sampleBand(idA, "A", true), sampleBand(idB, "B", false)),
            isArchived = false,
        )

        // 3. Save committet und gleicht Alarme normal ab
        coordinator.enqueueSave(
            year = 2026,
            visibleFavoriteIds = setOf(idB),
            knownEventIds = setOf(idA, idB),
            bandsSnapshot = listOf(sampleBand(idA, "A", false), sampleBand(idB, "B", true)),
            isArchived = false,
        )

        withTimeout(3_000) {
            coordinator.awaitIdle()
        }
        assertTrue("Worker muss nach Ausnahmen weiter aktiv bleiben", coordinator.isWorkerActive())
        coordinator.close()

        assertEquals(3, outcomes.size)
        assertFalse("Erster Save nach saveAction-Ausnahme muss committed=false sein", outcomes[0].committed)
        assertNotNull(outcomes[0].errorMessage)
        assertTrue("Zweiter Save muss trotz Alarm-Ausnahme committet sein", outcomes[1].committed)
        assertFalse("Zweiter Save muss alarmReconciled=false melden", outcomes[1].alarmReconciled)
        assertTrue("Dritter Save muss wieder vollständig erfolgreich sein", outcomes[2].committed && outcomes[2].alarmReconciled)
        assertEquals(setOf(idB), FestivalRepositoryManager.getPersistedFavoritesForYear(prefs, 2026))
    }

    @Test
    fun cancelledWorkerScope_neverLeavesAwaitIdleHanging() = runBlocking {
        val prefs = ThreadSafePrefs()
        val workerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        val coordinator = FavoriteSaveCoordinator(
            scope = workerScope,
            prefs = prefs,
            ioDispatcher = Dispatchers.IO,
            alarmReconciler = { _, _, _ -> },
        )

        workerScope.cancel()

        withTimeout(2_000) {
            coordinator.awaitIdle()
        }
        assertFalse(coordinator.isWorkerActive())
    }

    @Test
    fun processScopedWorker_survivesUiListenerDetachDuringRotationAndCompletesPendingSaves() = runBlocking {
        val idA = "evt_rhz_2026_band_a_live_1"
        val idB = "evt_rhz_2026_band_b_live_1"
        val prefs = ThreadSafePrefs()
        val processScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        val coordinator = FavoriteSaveCoordinator(
            scope = processScope,
            prefs = prefs,
            ioDispatcher = Dispatchers.IO,
            saveAction = { p, year, favs, known ->
                Thread.sleep(40)
                FestivalRepositoryManager.saveFavorites(p, year, favs, known)
            },
            alarmReconciler = { _, _, _ -> },
        )

        // Simuliere Activity-Listener vor Rotation
        coordinator.setResultListener { }
        coordinator.enqueueSave(
            year = 2026,
            visibleFavoriteIds = setOf(idA, idB),
            knownEventIds = setOf(idA, idB),
            bandsSnapshot = listOf(sampleBand(idA, "A", true), sampleBand(idB, "B", true)),
            isArchived = false,
        )

        // Simuliere sofortige Activity-Zerstörung / UI-Scope-Abbruch (Rotation): nur Listener lösen
        coordinator.setResultListener(null)

        // Simuliere neu erstellte Activity nach Rotation: wartet vor Load auf ausstehende Commits
        withTimeout(3_000) {
            coordinator.awaitIdle()
        }

        assertEquals(
            "Ausstehender Favorit darf bei Rotation/UI-Scope-Ende nicht verloren gehen",
            setOf(idA, idB),
            FestivalRepositoryManager.getPersistedFavoritesForYear(prefs, 2026),
        )
        coordinator.close()
        processScope.cancel()
    }

    @Test
    fun storageAndAlarmErrors_areReportedSeparatelyWithoutRollingBackCommittedFavorites() = runBlocking {
        val idA = "evt_rhz_2026_band_a_live_1"
        val idB = "evt_rhz_2026_band_b_live_1"
        val prefs = ThreadSafePrefs(
            initial = mapOf(FestivalRepositoryManager.getFavoriteKeyForYear(2026) to setOf(idA)),
        )
        val outcomes = Collections.synchronizedList(mutableListOf<FavoriteSaveResult>())

        val coordinator = FavoriteSaveCoordinator(
            scope = this,
            prefs = prefs,
            ioDispatcher = Dispatchers.IO,
            alarmReconciler = { bandsSnapshot, _, _ ->
                if (bandsSnapshot.any { it.id == idB && it.isFavorite }) {
                    throw SecurityException("AlarmManager-Berechtigung verweigert")
                }
            },
            onResult = { outcomes.add(it) },
        )

        // 1. Speichern erfolgreich, aber Alarmabgleich wirft Fehler -> getrennt melden, kein Speicherfehler, kein Lock, Favoriten bleiben gespeichert
        coordinator.enqueueSave(
            year = 2026,
            visibleFavoriteIds = setOf(idA, idB),
            knownEventIds = setOf(idA, idB),
            bandsSnapshot = listOf(sampleBand(idA, "A", true), sampleBand(idB, "B", true)),
            isArchived = false,
            previousVisibleFavoriteIds = setOf(idA),
        )
        coordinator.awaitIdle()

        assertEquals(1, outcomes.size)
        val alarmOnlyFailure = outcomes[0]
        assertTrue("Favoriten-Commit muss erfolgreich sein", alarmOnlyFailure.committed)
        assertFalse("Alarmabgleich muss als fehlgeschlagen markiert sein", alarmOnlyFailure.alarmReconciled)
        assertEquals("Speicherfehler darf bei reinem Alarmfehler nicht gesetzt sein", null, alarmOnlyFailure.storageErrorMessage)
        assertNotNull("Alarmfehler muss getrennt gemeldet werden", alarmOnlyFailure.alarmErrorMessage)
        assertFalse("Speicher darf bei reinem Alarmfehler nicht gesperrt werden", FestivalRepositoryManager.isLocked())
        assertEquals(setOf(idA, idB), FestivalRepositoryManager.getPersistedFavoritesForYear(prefs, 2026))

        // 2. Echter Speicherfehler (Commit schlägt fehl) -> nur storageErrorMessage, kein Alarmfehler
        prefs.failCommit = true
        coordinator.enqueueSave(
            year = 2026,
            visibleFavoriteIds = setOf(idA),
            knownEventIds = setOf(idA, idB),
            bandsSnapshot = listOf(sampleBand(idA, "A", true), sampleBand(idB, "B", false)),
            isArchived = false,
            previousVisibleFavoriteIds = setOf(idA, idB),
        )
        coordinator.awaitIdle()
        coordinator.close()

        assertEquals(2, outcomes.size)
        val storageOnlyFailure = outcomes[1]
        assertFalse(storageOnlyFailure.committed)
        assertNotNull("Speicherfehler muss gesetzt sein", storageOnlyFailure.storageErrorMessage)
        assertEquals("Alarmfehler darf bei fehlgeschlagenem Commit nicht gesetzt sein", null, storageOnlyFailure.alarmErrorMessage)
        assertEquals(setOf(idA, idB), storageOnlyFailure.persistedFavoriteIds)
        assertEquals(setOf(idA, idB), FestivalRepositoryManager.getPersistedFavoritesForYear(prefs, 2026))
    }

    @Test
    fun readErrors_neverOverwriteOrClearExistingFavorites() = runBlocking {
        val idA = "evt_rhz_2026_band_a_live_1"
        val idB = "evt_rhz_2026_band_b_live_1"
        val unknownId = "evt_rhz_2026_unknown_preserved_1"
        val backingPrefs = ThreadSafePrefs(
            initial = mapOf(
                FestivalRepositoryManager.getFavoriteKeyForYear(2026) to setOf(idA, unknownId),
                FestivalRepositoryManager.getFavoriteKeyForYear(2027) to setOf("evt_rhz_2027_accept_live_1"),
            ),
        )

        var failReads = true
        var writeAttempts = 0
        val readFailingPrefs = object : SharedPreferences by backingPrefs {
            override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? {
                if (failReads) throw ClassCastException("Simulierter Lesefehler für $key")
                return backingPrefs.getStringSet(key, defValues)
            }

            override fun edit(): SharedPreferences.Editor {
                writeAttempts++
                return backingPrefs.edit()
            }
        }

        // 1. saveFavorites bei Lesefehler: darf NICHT schreiben und bestehende/unbekannte Favoriten nicht überschreiben
        val saveOk = FestivalRepositoryManager.saveFavorites(
            prefs = readFailingPrefs,
            year = 2026,
            favoriteIds = setOf(idA, idB),
            knownEventIds = setOf(idA, idB),
        )
        assertFalse("saveFavorites muss bei Lesefehler false zurückgeben", saveOk)
        assertEquals("Bei Lesefehler darf kein Schreibvorgang gestartet werden", 0, writeAttempts)
        assertTrue("Speichersperre muss nach Lesefehler aktiv sein", FestivalRepositoryManager.isLocked())

        // 2. Migrationen bei Lesefehler: dürfen nichts überschreiben und melden isSuccess=false
        FestivalRepositoryManager.unlockStorageForTesting()
        val yearMig = FestivalRepositoryManager.migrateOrGetYearFavorites(readFailingPrefs, 2027)
        assertFalse(yearMig.isSuccess)
        assertEquals(0, writeAttempts)

        FestivalRepositoryManager.unlockStorageForTesting()
        val mig2026 = FestivalRepositoryManager.migrateOrGetFavorites(readFailingPrefs, listOf(sampleBand(idA, "A")))
        assertFalse(mig2026.isSuccess)
        assertEquals(0, writeAttempts)

        // 3. FavoriteSaveCoordinator bei Lesefehler beim Zurücklesen: persistedFavoriteIds muss null sein (NIEMALS emptySet!)
        FestivalRepositoryManager.unlockStorageForTesting()
        val outcomes = Collections.synchronizedList(mutableListOf<FavoriteSaveResult>())
        val coordinator = FavoriteSaveCoordinator(
            scope = this,
            prefs = readFailingPrefs,
            ioDispatcher = Dispatchers.IO,
            alarmReconciler = { _, _, _ -> },
            onResult = { outcomes.add(it) },
        )
        coordinator.enqueueSave(
            year = 2026,
            visibleFavoriteIds = setOf(idA, idB),
            knownEventIds = setOf(idA, idB),
            bandsSnapshot = listOf(sampleBand(idA, "A", true), sampleBand(idB, "B", true)),
            isArchived = false,
            previousVisibleFavoriteIds = setOf(idA),
        )
        coordinator.awaitIdle()
        coordinator.close()

        assertEquals(1, outcomes.size)
        val res = outcomes.single()
        assertFalse(res.committed)
        assertNotNull(res.storageErrorMessage)
        assertEquals("Bei Lesefehler darf persistedFavoriteIds nicht als emptySet() erfunden werden", null, res.persistedFavoriteIds)
        assertEquals("Vorheriger UI-Favoritenstand muss für sicheres Rollback erhalten bleiben", setOf(idA), res.previousVisibleFavoriteIds)

        // Nach Aufhebung des Lesefehlers sind sämtliche bestehenden und unbekannten Favoriten im Speicher vollständig erhalten
        failReads = false
        assertEquals(setOf(idA, unknownId), FestivalRepositoryManager.getPersistedFavoritesForYear(backingPrefs, 2026))
        assertEquals(setOf("evt_rhz_2027_accept_live_1"), FestivalRepositoryManager.getPersistedFavoritesForYear(backingPrefs, 2027))
    }

    @Test
    fun storageAndAlarmErrorsDuringActivityRecreation_areBufferedAndDeliveredToReattachedListener() = runBlocking {
        val idA = "evt_rhz_2026_band_a_live_1"
        val idB = "evt_rhz_2026_band_b_live_1"
        val prefs = ThreadSafePrefs(
            initial = mapOf(FestivalRepositoryManager.getFavoriteKeyForYear(2026) to setOf(idA)),
            failCommit = true,
        )
        val processScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        var failAlarm = false
        val coordinator = FavoriteSaveCoordinator(
            scope = processScope,
            prefs = prefs,
            ioDispatcher = Dispatchers.IO,
            alarmReconciler = { _, _, _ ->
                if (failAlarm) throw SecurityException("AlarmManager verweigert")
            },
        )

        // 1. Speicherfehler tritt auf, während wegen Activity-Neuerstellung kein UI-Listener gebunden ist
        coordinator.setResultListener(null)
        coordinator.enqueueSave(
            year = 2026,
            visibleFavoriteIds = setOf(idA, idB),
            knownEventIds = setOf(idA, idB),
            bandsSnapshot = listOf(sampleBand(idA, "A", true), sampleBand(idB, "B", true)),
            isArchived = false,
            previousVisibleFavoriteIds = setOf(idA),
        )
        withTimeout(3_000) { coordinator.awaitIdle() }

        // Neu erstellte Activity registriert ihren Listener -> gepufferter Speicherfehler muss sofort zugestellt werden
        val deliveredToRecreatedActivity = Collections.synchronizedList(mutableListOf<FavoriteSaveResult>())
        coordinator.setResultListener { deliveredToRecreatedActivity.add(it) }

        assertEquals(1, deliveredToRecreatedActivity.size)
        val bufferedStorageErr = deliveredToRecreatedActivity[0]
        assertFalse(bufferedStorageErr.committed)
        assertNotNull("Speicherfehler muss nach Activity-Neuerstellung sichtbar zugestellt werden", bufferedStorageErr.storageErrorMessage)
        assertEquals(null, bufferedStorageErr.alarmErrorMessage)

        // 2. Gleiches für reinen Alarmfehler nach erfolgreichem Commit während erneuter Activity-Neuerstellung
        FestivalRepositoryManager.unlockStorageForTesting()
        prefs.failCommit = false
        failAlarm = true
        coordinator.setResultListener(null)
        coordinator.enqueueSave(
            year = 2026,
            visibleFavoriteIds = setOf(idA, idB),
            knownEventIds = setOf(idA, idB),
            bandsSnapshot = listOf(sampleBand(idA, "A", true), sampleBand(idB, "B", true)),
            isArchived = false,
            previousVisibleFavoriteIds = setOf(idA),
        )
        withTimeout(3_000) { coordinator.awaitIdle() }

        val deliveredAfterSecondRecreation = Collections.synchronizedList(mutableListOf<FavoriteSaveResult>())
        coordinator.setResultListener { deliveredAfterSecondRecreation.add(it) }

        assertEquals(1, deliveredAfterSecondRecreation.size)
        val bufferedAlarmErr = deliveredAfterSecondRecreation[0]
        assertTrue("Favorit muss trotz Alarmfehler committet sein", bufferedAlarmErr.committed)
        assertFalse(bufferedAlarmErr.alarmReconciled)
        assertEquals(null, bufferedAlarmErr.storageErrorMessage)
        assertNotNull("Alarmfehler muss nach Activity-Neuerstellung getrennt zugestellt werden", bufferedAlarmErr.alarmErrorMessage)
        assertEquals(setOf(idA, idB), FestivalRepositoryManager.getPersistedFavoritesForYear(prefs, 2026))

        coordinator.close()
        processScope.cancel()
    }

    @Test
    fun staleErrorResults_neverOverwriteNewerSuccessfulFavoriteChanges() = runBlocking {
        val idA = "evt_rhz_2026_band_a_live_1"
        val idB = "evt_rhz_2026_band_b_live_1"

        // 1. Direkte Prüfung von shouldApplyResult gegen veraltete Fehler- und Warn-Ergebnisse
        val staleStorageError = FavoriteSaveResult(
            sequenceNumber = 1L,
            year = 2026,
            committed = false,
            skippedAsStale = false,
            alarmReconciled = false,
            persistedFavoriteIds = setOf(idA),
            storageErrorMessage = "Alter Schreibfehler",
        )
        val staleAlarmWarning = FavoriteSaveResult(
            sequenceNumber = 1L,
            year = 2026,
            committed = true,
            skippedAsStale = false,
            alarmReconciled = false,
            persistedFavoriteIds = setOf(idA),
            alarmErrorMessage = "Alter Alarmhinweis",
        )
        val newerSuccess = FavoriteSaveResult(
            sequenceNumber = 2L,
            year = 2026,
            committed = true,
            skippedAsStale = false,
            alarmReconciled = true,
            persistedFavoriteIds = setOf(idA, idB),
        )

        assertTrue(FavoriteSaveCoordinator.shouldApplyResult(newerSuccess, lastCommittedSeqForYear = 2L, lastAppliedSeqForYear = 0L))
        assertFalse(
            "Veralteter Speicherfehler darf neueren Commit nicht überschreiben",
            FavoriteSaveCoordinator.shouldApplyResult(staleStorageError, lastCommittedSeqForYear = 2L, lastAppliedSeqForYear = 0L),
        )
        assertFalse(
            "Veralteter Speicherfehler darf bereits angewendetes neueres Ergebnis nicht überschreiben",
            FavoriteSaveCoordinator.shouldApplyResult(staleStorageError, lastCommittedSeqForYear = 0L, lastAppliedSeqForYear = 2L),
        )
        assertFalse(
            "Veralteter Alarmhinweis darf neueren Commit nicht überschreiben",
            FavoriteSaveCoordinator.shouldApplyResult(staleAlarmWarning, lastCommittedSeqForYear = 2L, lastAppliedSeqForYear = 0L),
        )

        // 2. End-to-End im Coordinator: Fehler #1 während Listener gelöst, danach Erfolg #2 -> Fehler #1 darf bei Reattach NICHT nachgereicht werden
        val prefs = ThreadSafePrefs()
        val processScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        var attempt = 0
        val coordinator = FavoriteSaveCoordinator(
            scope = processScope,
            prefs = prefs,
            ioDispatcher = Dispatchers.IO,
            saveAction = { p, year, favs, known ->
                attempt++
                if (attempt == 1) false else FestivalRepositoryManager.saveFavorites(p, year, favs, known)
            },
            alarmReconciler = { _, _, _ -> },
        )

        coordinator.setResultListener(null)
        coordinator.enqueueSave(
            year = 2026,
            visibleFavoriteIds = setOf(idA),
            knownEventIds = setOf(idA, idB),
            bandsSnapshot = listOf(sampleBand(idA, "A", true), sampleBand(idB, "B", false)),
            isArchived = false,
        )
        coordinator.enqueueSave(
            year = 2026,
            visibleFavoriteIds = setOf(idA, idB),
            knownEventIds = setOf(idA, idB),
            bandsSnapshot = listOf(sampleBand(idA, "A", true), sampleBand(idB, "B", true)),
            isArchived = false,
        )
        withTimeout(3_000) { coordinator.awaitIdle() }

        val reattachedReceived = Collections.synchronizedList(mutableListOf<FavoriteSaveResult>())
        coordinator.setResultListener { reattachedReceived.add(it) }

        assertTrue(
            "Veralteter Fehler #1 darf nach neuerem erfolgreichem Commit #2 nicht mehr ausgeliefert werden",
            reattachedReceived.isEmpty(),
        )
        assertEquals(setOf(idA, idB), FestivalRepositoryManager.getPersistedFavoritesForYear(prefs, 2026))

        coordinator.close()
        processScope.cancel()
    }
}

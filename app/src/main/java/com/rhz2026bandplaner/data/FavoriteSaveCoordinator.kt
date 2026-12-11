package com.rhz2026bandplaner.data

import android.content.Context
import android.content.SharedPreferences
import com.rhz2026bandplaner.logic.reconcileAlarms
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Beschreibt eine abgesicherte Favoriten-Speicheranforderung für ein konkretes Festivaljahr.
 */
data class FavoriteSaveRequest(
    val sequenceNumber: Long,
    val year: Int,
    val visibleFavoriteIds: Set<String>,
    val knownEventIds: Set<String>,
    val bandsSnapshot: List<FestivalBand>,
    val isArchived: Boolean,
    val previousVisibleFavoriteIds: Set<String>? = null,
)

/**
 * Ergebnis eines ausgeführten, fehlgeschlagenen oder als veraltet übersprungenen Favoriten-Speichervorgangs.
 *
 * Speicher- und Alarmfehler werden strikt getrennt geführt ([storageErrorMessage] vs. [alarmErrorMessage]).
 * [persistedFavoriteIds] ist `null`, wenn das Zurücklesen aus dem Speicher fehlgeschlagen ist –
 * ein Lesefehler darf niemals als leere Favoritenliste (`emptySet()`) interpretiert werden.
 */
data class FavoriteSaveResult(
    val sequenceNumber: Long,
    val year: Int,
    val committed: Boolean,
    val skippedAsStale: Boolean,
    val alarmReconciled: Boolean,
    val persistedFavoriteIds: Set<String>?,
    val storageErrorMessage: String? = null,
    val alarmErrorMessage: String? = null,
    val previousVisibleFavoriteIds: Set<String>? = null,
) {
    /** Abwärtskompatible Gesamt-Fehlermeldung (Speicherfehler hat Vorrang vor Alarmhinweis). */
    val errorMessage: String?
        get() = storageErrorMessage ?: alarmErrorMessage
}

/**
 * Serialisiert asynchrone Favoriten-Speichervorgänge zuverlässig in strikter FIFO-Reihenfolge,
 * verhindert Überschreibungen durch veraltete Speichervorgänge pro Festivaljahr,
 * erhält unbekannte/nicht mehr zuordenbare Favoriten und aktualisiert Alarme erst nach
 * nachweislich erfolgreichem Commit.
 *
 * Speicherfehler, Lesefehler und Alarmfehler werden sauber getrennt gemeldet;
 * Ausnahmen im Worker beenden diesen nicht und blockieren [awaitIdle] zu keinem Zeitpunkt dauerhaft.
 */
class FavoriteSaveCoordinator(
    scope: CoroutineScope,
    private val prefs: SharedPreferences,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val saveAction: (SharedPreferences, Int, Set<String>, Set<String>) -> Boolean = { p, year, favs, known ->
        FestivalRepositoryManager.saveFavorites(
            prefs = p,
            year = year,
            favoriteIds = favs,
            knownEventIds = known,
        )
    },
    private val readPersistedAction: (SharedPreferences, Int) -> Set<String> = { p, year ->
        FestivalRepositoryManager.getPersistedFavoritesForYear(p, year)
    },
    private val alarmReconciler: (List<FestivalBand>, Int, Boolean) -> Unit,
    private val onResult: (FavoriteSaveResult) -> Unit = {},
) {
    private sealed interface QueueCommand {
        data class Save(val request: FavoriteSaveRequest) : QueueCommand
        data class Barrier(val deferred: CompletableDeferred<Unit>) : QueueCommand
    }

    private val sequenceCounter = AtomicLong(0L)
    private val latestEnqueuedSeqByYear = ConcurrentHashMap<Int, Long>()
    private val latestCommittedSeqByYear = ConcurrentHashMap<Int, Long>()
    private val executionMutex = Mutex()
    private val queue = Channel<QueueCommand>(Channel.UNLIMITED)
    private val pendingBarriers = Collections.newSetFromMap(ConcurrentHashMap<CompletableDeferred<Unit>, Boolean>())
    private val listenerLock = Any()
    private val dynamicResultListener = AtomicReference<((FavoriteSaveResult) -> Unit)?>(null)
    private val pendingUndeliveredResults = ArrayDeque<FavoriteSaveResult>()

    companion object {
        /**
         * Prüft, ob ein eingetroffenes [FavoriteSaveResult] auf den aktuellen UI-Zustand
         * angewendet werden darf.
         *
         * Veraltete Fehlerergebnisse (z. B. `sequenceNumber <= lastCommittedSeqForYear` bei
         * fehlgeschlagenem Commit oder älter als ein bereits verarbeitetes Ergebnis desselben Jahres)
         * werden verworfen, damit neuere erfolgreiche Favoritenänderungen niemals überschrieben
         * oder zurückgesetzt werden.
         */
        fun shouldApplyResult(
            result: FavoriteSaveResult,
            lastCommittedSeqForYear: Long,
            lastAppliedSeqForYear: Long = 0L,
        ): Boolean {
            if (result.skippedAsStale) return false
            if (result.sequenceNumber < lastAppliedSeqForYear) return false
            if (!result.committed && result.sequenceNumber <= lastCommittedSeqForYear) return false
            if (result.committed && !result.alarmReconciled && result.sequenceNumber < lastCommittedSeqForYear) return false
            return true
        }
    }

    private val workerJob: Job = scope.launch(ioDispatcher) {
        try {
            for (command in queue) {
                when (command) {
                    is QueueCommand.Save -> {
                        val result = try {
                            executeSaveLocked(command.request)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (t: Throwable) {
                            FavoriteSaveResult(
                                sequenceNumber = command.request.sequenceNumber,
                                year = command.request.year,
                                committed = false,
                                skippedAsStale = false,
                                alarmReconciled = false,
                                persistedFavoriteIds = safeReadPersistedOrNull(command.request.year),
                                storageErrorMessage = "Unerwarteter Speicherfehler: ${t.message ?: t.javaClass.simpleName}",
                                alarmErrorMessage = null,
                                previousVisibleFavoriteIds = command.request.previousVisibleFavoriteIds,
                            )
                        }
                        deliverResultSafely(result)
                    }
                    is QueueCommand.Barrier -> {
                        completeBarrier(command.deferred)
                    }
                }
            }
        } finally {
            completeAllPendingBarriers()
        }
    }.also { job ->
        job.invokeOnCompletion {
            completeAllPendingBarriers()
        }
    }

    /**
     * Registriert oder entfernt einen UI-Listener für Speicherergebnisse, ohne den
     * Hintergrund-Worker bei Activity-Wechsel oder Rotation zu beenden.
     *
     * Während einer Activity-Neuerstellung ohne aktiven Listener aufgetretene Speicher- oder
     * Alarmfehler werden gepuffert und beim erneuten Registrieren nachgereicht, sofern sie
     * nicht zwischenzeitlich durch neuere erfolgreiche Commits überholt wurden.
     */
    fun setResultListener(listener: ((FavoriteSaveResult) -> Unit)?) {
        val toDeliver: List<FavoriteSaveResult> = synchronized(listenerLock) {
            dynamicResultListener.set(listener)
            if (listener == null || pendingUndeliveredResults.isEmpty()) {
                emptyList()
            } else {
                val drained = pendingUndeliveredResults.toList()
                pendingUndeliveredResults.clear()
                drained.filter { pending ->
                    shouldApplyResult(
                        result = pending,
                        lastCommittedSeqForYear = latestCommittedSeqByYear[pending.year] ?: 0L,
                    )
                }
            }
        }
        if (listener != null) {
            toDeliver.forEach { pending ->
                try {
                    listener.invoke(pending)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // UI-Listener-Fehler dürfen den Worker nicht beenden
                }
            }
        }
    }

    /**
     * Erzeugt die nächste streng monoton steigende Sequenznummer für ein Festivaljahr.
     */
    fun nextSequenceNumber(year: Int): Long {
        val seq = sequenceCounter.incrementAndGet()
        latestEnqueuedSeqByYear.compute(year) { _, current ->
            if (current == null || seq > current) seq else current
        }
        return seq
    }

    /**
     * Reiht eine Favoritenänderung sofort und nicht-blockierend in die strikt sequenzielle
     * IO-Warteschlange ein. Schlägt das Einreihen fehl (z. B. bei geschlossener Queue oder
     * beendetem Worker), wird der Fehler nicht still ignoriert, sondern sofort als
     * fehlgeschlagenes [FavoriteSaveResult] gemeldet.
     */
    fun enqueueSave(
        year: Int,
        visibleFavoriteIds: Set<String>,
        knownEventIds: Set<String>,
        bandsSnapshot: List<FestivalBand>,
        isArchived: Boolean,
        previousVisibleFavoriteIds: Set<String>? = null,
    ): Long {
        val seq = nextSequenceNumber(year)
        val request = FavoriteSaveRequest(
            sequenceNumber = seq,
            year = year,
            visibleFavoriteIds = visibleFavoriteIds.toSet(),
            knownEventIds = knownEventIds.toSet(),
            bandsSnapshot = bandsSnapshot.toList(),
            isArchived = isArchived,
            previousVisibleFavoriteIds = previousVisibleFavoriteIds?.toSet(),
        )
        val workerActive = workerJob.isActive
        val sendResult = if (workerActive) {
            queue.trySend(QueueCommand.Save(request))
        } else {
            null
        }
        if (sendResult == null || !sendResult.isSuccess) {
            deliverResultSafely(
                FavoriteSaveResult(
                    sequenceNumber = seq,
                    year = year,
                    committed = false,
                    skippedAsStale = false,
                    alarmReconciled = false,
                    persistedFavoriteIds = safeReadPersistedOrNull(year),
                    storageErrorMessage = "Favorit konnte nicht in die Speicherwarteschlange eingereiht werden.",
                    alarmErrorMessage = null,
                    previousVisibleFavoriteIds = request.previousVisibleFavoriteIds,
                ),
            )
        }
        return seq
    }

    /**
     * Führt einen konkreten Speichervorgang unter Ausschluss gleichzeitiger Schreibzugriffe aus.
     * Veraltete Speichervorgänge (sequenceNumber <= bereits committete Sequenznummer desselben Jahres)
     * werden verworfen, ohne neuere Änderungen zu überschreiben oder Alarme neu zu planen.
     */
    suspend fun executeSaveLocked(request: FavoriteSaveRequest): FavoriteSaveResult = executionMutex.withLock {
        val lastCommittedSeq = latestCommittedSeqByYear[request.year] ?: 0L
        if (request.sequenceNumber <= lastCommittedSeq) {
            return@withLock FavoriteSaveResult(
                sequenceNumber = request.sequenceNumber,
                year = request.year,
                committed = false,
                skippedAsStale = true,
                alarmReconciled = false,
                persistedFavoriteIds = safeReadPersistedOrNull(request.year),
                storageErrorMessage = null,
                alarmErrorMessage = null,
                previousVisibleFavoriteIds = request.previousVisibleFavoriteIds,
            )
        }

        var saveError: String? = null
        val committed = try {
            saveAction(
                prefs,
                request.year,
                request.visibleFavoriteIds,
                request.knownEventIds,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            saveError = "Speicherfehler beim Schreiben: ${t.message ?: t.javaClass.simpleName}"
            false
        }

        val persistedAfter = safeReadPersistedOrNull(request.year)

        if (!committed) {
            return@withLock FavoriteSaveResult(
                sequenceNumber = request.sequenceNumber,
                year = request.year,
                committed = false,
                skippedAsStale = false,
                alarmReconciled = false,
                persistedFavoriteIds = persistedAfter,
                storageErrorMessage = saveError ?: "Favorit konnte nicht gespeichert werden (Speicher gesperrt oder Schreibfehler).",
                alarmErrorMessage = null,
                previousVisibleFavoriteIds = request.previousVisibleFavoriteIds,
            )
        }

        latestCommittedSeqByYear[request.year] = request.sequenceNumber

        // Alarmplanung strikt erst nach nachweislich erfolgreichem Commit; Fehler dort werden getrennt gemeldet
        var alarmError: String? = null
        val alarmReconciled = try {
            alarmReconciler(request.bandsSnapshot, request.year, request.isArchived)
            true
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            alarmError = "Alarmabgleich nach Speicherung fehlgeschlagen: ${t.message ?: t.javaClass.simpleName}"
            false
        }

        return@withLock FavoriteSaveResult(
            sequenceNumber = request.sequenceNumber,
            year = request.year,
            committed = true,
            skippedAsStale = false,
            alarmReconciled = alarmReconciled,
            persistedFavoriteIds = persistedAfter,
            storageErrorMessage = null,
            alarmErrorMessage = alarmError,
            previousVisibleFavoriteIds = request.previousVisibleFavoriteIds,
        )
    }

    /**
     * Wartet, bis sämtliche zuvor eingereihten Favoriten-Speichervorgänge vollständig
     * abgearbeitet wurden (z. B. unmittelbar vor einem Festivaljahr-Wechsel oder nach Rotation).
     * Blockiert niemals dauerhaft, auch wenn der Worker beendet oder abgebrochen wird.
     */
    suspend fun awaitIdle() {
        if (!workerJob.isActive) {
            completeAllPendingBarriers()
            return
        }
        val barrier = CompletableDeferred<Unit>()
        pendingBarriers.add(barrier)
        val sent = queue.trySend(QueueCommand.Barrier(barrier))
        if (!sent.isSuccess || !workerJob.isActive) {
            completeBarrier(barrier)
            return
        }
        barrier.await()
    }

    /**
     * Führt eine kritische Datenoperation (z. B. atomare Online-Paketaktivierung oder Reset)
     * exklusiv gegenüber Favoriten-Schreibvorgängen aus.
     *
     * Wartet zunächst auf alle zuvor eingereihten Favoriten-Commits ([awaitIdle]) und hält
     * während [block] den [executionMutex]. Neu eintreffende Favoriten-Änderungen bleiben
     * verlustfrei in der FIFO-Warteschlange und werden direkt im Anschluss abgearbeitet.
     */
    suspend fun <T> runExclusiveWithFavorites(block: suspend () -> T): T {
        awaitIdle()
        return executionMutex.withLock {
            block()
        }
    }

    /**
     * Gibt die zuletzt erfolgreich committete Sequenznummer eines Jahres zurück.
     */
    fun lastCommittedSequence(year: Int): Long = latestCommittedSeqByYear[year] ?: 0L

    /**
     * Gibt zurück, ob der Hintergrund-Worker noch aktiv ist.
     */
    fun isWorkerActive(): Boolean = workerJob.isActive

    /**
     * Beendet den Hintergrund-Worker sauber (nach Abarbeitung ausstehender Befehle).
     */
    fun close() {
        queue.close()
        if (!workerJob.isActive) {
            completeAllPendingBarriers()
        }
    }

    private fun safeReadPersistedOrNull(year: Int): Set<String>? {
        return try {
            readPersistedAction(prefs, year).toSet()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    private fun deliverResultSafely(result: FavoriteSaveResult) {
        try {
            onResult(result)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Listener-Fehler dürfen den Worker nicht beenden
        }
        val activeListener = synchronized(listenerLock) {
            val current = dynamicResultListener.get()
            if (current == null) {
                if (result.committed && result.alarmReconciled) {
                    // Neuerer erfolgreicher Commit überholt ältere gepufferte Fehler/Warnungen desselben Jahres
                    pendingUndeliveredResults.removeAll { it.year == result.year && it.sequenceNumber < result.sequenceNumber }
                } else {
                    val isActionableErrorOrWarning = !result.skippedAsStale
                    val lastCommitted = latestCommittedSeqByYear[result.year] ?: 0L
                    if (isActionableErrorOrWarning && shouldApplyResult(result, lastCommitted)) {
                        pendingUndeliveredResults.removeAll { it.year == result.year && it.sequenceNumber < result.sequenceNumber }
                        pendingUndeliveredResults.addLast(result)
                    }
                }
            }
            current
        }
        if (activeListener != null) {
            try {
                activeListener.invoke(result)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // UI-Listener-Fehler dürfen den Worker nicht beenden
            }
        }
    }

    private fun completeBarrier(barrier: CompletableDeferred<Unit>) {
        pendingBarriers.remove(barrier)
        if (!barrier.isCompleted) {
            barrier.complete(Unit)
        }
    }

    private fun completeAllPendingBarriers() {
        while (true) {
            val pending = queue.tryReceive().getOrNull() ?: break
            if (pending is QueueCommand.Barrier) {
                completeBarrier(pending.deferred)
            }
        }
        pendingBarriers.toList().forEach { completeBarrier(it) }
    }
}

/**
 * Prozessweiter Lebenszyklus-Halter für [FavoriteSaveCoordinator].
 * Verhindert den Verlust ausstehender Favoriten-Speichervorgänge bei Bildschirmrotation,
 * Activity-Neuerstellung oder Beendigung des UI-CoroutineScope.
 */
object FavoriteSaveRuntime {
    private val lock = Any()
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var coordinator: FavoriteSaveCoordinator? = null

    fun getOrCreate(
        context: Context,
        prefs: SharedPreferences,
    ): FavoriteSaveCoordinator {
        val existing = coordinator
        if (existing != null && existing.isWorkerActive()) {
            return existing
        }
        return synchronized(lock) {
            val current = coordinator
            if (current != null && current.isWorkerActive()) {
                current
            } else {
                val appContext = context.applicationContext ?: context
                FavoriteSaveCoordinator(
                    scope = appScope,
                    prefs = prefs,
                    ioDispatcher = Dispatchers.IO,
                    alarmReconciler = { bandsSnapshot, year, isArchived ->
                        reconcileAlarms(
                            context = appContext,
                            allBands = bandsSnapshot,
                            selectedYear = year,
                            isArchived = isArchived,
                        )
                    },
                ).also { coordinator = it }
            }
        }
    }
}

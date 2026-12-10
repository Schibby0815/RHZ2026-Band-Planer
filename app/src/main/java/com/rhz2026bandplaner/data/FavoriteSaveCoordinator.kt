package com.rhz2026bandplaner.data

import android.content.SharedPreferences
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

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
)

/**
 * Ergebnis eines ausgeführten oder als veraltet übersprungenen Favoriten-Speichervorgangs.
 */
data class FavoriteSaveResult(
    val sequenceNumber: Long,
    val year: Int,
    val committed: Boolean,
    val skippedAsStale: Boolean,
    val alarmReconciled: Boolean,
    val persistedFavoriteIds: Set<String>,
)

/**
 * Serialisiert asynchrone Favoriten-Speichervorgänge zuverlässig in strikter FIFO-Reihenfolge,
 * verhindert Überschreibungen durch veraltete Speichervorgänge pro Festivaljahr,
 * erhält unbekannte/nicht mehr zuordenbare Favoriten und aktualisiert Alarme erst nach
 * nachweislich erfolgreichem Commit.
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

    private val workerJob: Job = scope.launch(ioDispatcher) {
        for (command in queue) {
            when (command) {
                is QueueCommand.Save -> {
                    val result = executeSaveLocked(command.request)
                    onResult(result)
                }
                is QueueCommand.Barrier -> {
                    command.deferred.complete(Unit)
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
     * IO-Warteschlange ein.
     */
    fun enqueueSave(
        year: Int,
        visibleFavoriteIds: Set<String>,
        knownEventIds: Set<String>,
        bandsSnapshot: List<FestivalBand>,
        isArchived: Boolean,
    ): Long {
        val seq = nextSequenceNumber(year)
        val request = FavoriteSaveRequest(
            sequenceNumber = seq,
            year = year,
            visibleFavoriteIds = visibleFavoriteIds.toSet(),
            knownEventIds = knownEventIds.toSet(),
            bandsSnapshot = bandsSnapshot.toList(),
            isArchived = isArchived,
        )
        queue.trySend(QueueCommand.Save(request))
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
                persistedFavoriteIds = readPersistedAction(prefs, request.year),
            )
        }

        val committed = saveAction(
            prefs,
            request.year,
            request.visibleFavoriteIds,
            request.knownEventIds,
        )
        val persistedAfter = readPersistedAction(prefs, request.year)

        if (!committed) {
            return@withLock FavoriteSaveResult(
                sequenceNumber = request.sequenceNumber,
                year = request.year,
                committed = false,
                skippedAsStale = false,
                alarmReconciled = false,
                persistedFavoriteIds = persistedAfter,
            )
        }

        latestCommittedSeqByYear[request.year] = request.sequenceNumber

        // Alarmplanung strikt erst nach nachweislich erfolgreichem Commit
        alarmReconciler(request.bandsSnapshot, request.year, request.isArchived)

        return@withLock FavoriteSaveResult(
            sequenceNumber = request.sequenceNumber,
            year = request.year,
            committed = true,
            skippedAsStale = false,
            alarmReconciled = true,
            persistedFavoriteIds = persistedAfter,
        )
    }

    /**
     * Wartet, bis sämtliche zuvor eingereihten Favoriten-Speichervorgänge vollständig
     * abgearbeitet wurden (z. B. unmittelbar vor einem Festivaljahr-Wechsel).
     */
    suspend fun awaitIdle() {
        if (!workerJob.isActive) return
        val barrier = CompletableDeferred<Unit>()
        val sent = queue.trySend(QueueCommand.Barrier(barrier))
        if (sent.isSuccess) {
            barrier.await()
        }
    }

    /**
     * Gibt die zuletzt erfolgreich committete Sequenznummer eines Jahres zurück.
     */
    fun lastCommittedSequence(year: Int): Long = latestCommittedSeqByYear[year] ?: 0L

    /**
     * Beendet den Hintergrund-Worker sauber (nach Abarbeitung ausstehender Befehle).
     */
    fun close() {
        queue.close()
    }
}

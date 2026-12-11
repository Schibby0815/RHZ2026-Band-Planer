package com.rhz2026bandplaner.logic

import com.rhz2026bandplaner.data.EventStatus
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalBand
import java.time.Clock
import java.time.Instant

/**
 * Fachliche Zusammenfassung der Auswirkungen eines dynamischen Alarmabgleichs auf eigene Favoriten.
 */
data class AlarmImpactSummary(
    val adjustedTimeOrDayEventIds: List<String> = emptyList(),
    val adjustedStageEventIds: List<String> = emptyList(),
    val cancelledForBandCancellationEventIds: List<String> = emptyList(),
    val newlyScheduledEventIds: List<String> = emptyList(),
    val cancelledForUnfavoriteOrOtherEventIds: List<String> = emptyList(),
    val failedEventIds: List<String> = emptyList(),
) {
    val hasAnyFavoriteImpact: Boolean
        get() = adjustedTimeOrDayEventIds.isNotEmpty() ||
            adjustedStageEventIds.isNotEmpty() ||
            cancelledForBandCancellationEventIds.isNotEmpty() ||
            newlyScheduledEventIds.isNotEmpty() ||
            failedEventIds.isNotEmpty()

    /**
     * Erzeugt eine knappe, verständliche Nutzermeldung gemäß Phase-09-Vorgaben.
     */
    fun buildUserNotice(): String? {
        if (failedEventIds.isNotEmpty()) {
            return "Erinnerungen konnten noch nicht vollständig aktualisiert werden."
        }
        val parts = mutableListOf<String>()
        if (adjustedTimeOrDayEventIds.isNotEmpty()) {
            parts.add(
                if (adjustedTimeOrDayEventIds.size == 1) {
                    "Erinnerung wurde an die neue Auftrittszeit angepasst."
                } else {
                    "${adjustedTimeOrDayEventIds.size} Erinnerungen wurden an neue Auftrittszeiten angepasst."
                }
            )
        }
        if (adjustedStageEventIds.isNotEmpty()) {
            parts.add(
                if (adjustedStageEventIds.size == 1) {
                    "Erinnerung wurde an die neue Bühne angepasst."
                } else {
                    "${adjustedStageEventIds.size} Erinnerungen wurden an neue Bühnen angepasst."
                }
            )
        }
        if (cancelledForBandCancellationEventIds.isNotEmpty()) {
            parts.add(
                if (cancelledForBandCancellationEventIds.size == 1) {
                    "Erinnerung wegen Bandabsage deaktiviert."
                } else {
                    "${cancelledForBandCancellationEventIds.size} Erinnerungen wegen Bandabsagen deaktiviert."
                }
            )
        }
        if (newlyScheduledEventIds.isNotEmpty() && parts.isEmpty()) {
            parts.add(
                if (newlyScheduledEventIds.size == 1) {
                    "Erinnerung für neu terminierten Favoriten eingerichtet."
                } else {
                    "${newlyScheduledEventIds.size} Erinnerungen für neu terminierte Favoriten eingerichtet."
                }
            )
        }
        return if (parts.isEmpty()) null else parts.joinToString(" ")
    }
}

/**
 * Vollständiges Ergebnis eines dynamischen Alarmabgleichs.
 */
data class AlarmReconciliationResult(
    val success: Boolean,
    val activeYear: Int?,
    val scheduledCount: Int,
    val updatedCount: Int,
    val cancelledCount: Int,
    val unchangedCount: Int,
    val failedEventIds: List<String>,
    val errorMessage: String?,
    val targetKey: String?,
    val impactSummary: AlarmImpactSummary,
)

/**
 * Zentraler, idempotenter und fehlertoleranter Alarmabgleich (Phase 09).
 *
 * Grundsätze:
 * - Ermittelt Soll-Alarme ausschließlich aus dem aktuell gültigen, nicht-archivierten Festivaljahr,
 *   den gespeicherten Favoriten und der gewählten Vorlaufzeit in der Zeitzone Europe/Berlin.
 * - Ignoriert strikt archivierte Jahre, abgesagte Events (`EventStatus.CANCELLED`), vergangene Events,
 *   unvollständig terminierte Events sowie Events mit bereits verstrichener Vorlaufzeit.
 * - Idempotent: Identische bereits eingeplante Alarme werden bei wiederholtem Abgleich ohne
 *   `forceReschedule` nicht unnötig neu angelegt oder verdoppelt.
 * - Gezielte Stornierung: Storniert ausschließlich eigene, bekannte Event-IDs (getrackte Alarme +
 *   bekannte Events des Pakets über `FLAG_NO_CREATE`), niemals fremde oder mehrdeutige historische IDs.
 * - Fehlertolerant & fortsetzbar: Bei Teilfehlern oder Schreibfehlern bleibt `pendingSyncTargetKey`
 *   dauerhaft gesetzt, sodass der Abgleich nach Neustart oder erneutem Versuch zuverlässig fortgesetzt wird.
 */
class DynamicAlarmReconciler(
    private val delegate: AlarmDelegate,
    private val syncStorage: AlarmSyncStorage,
    private val clock: Clock = Clock.system(FESTIVAL_ZONE),
) {
    fun reconcile(
        activeYear: Int?,
        isActiveYearArchived: Boolean,
        allBandsInActiveYear: List<FestivalBand>,
        favoriteEventIds: Set<String>,
        reminderMinutes: Int,
        isNotificationPermitted: Boolean = true,
        isExactAlarmPermitted: Boolean = true,
        packageSequence: Int = 1,
        targetKey: String = "year=${activeYear ?: 0}|seq=$packageSequence",
        forceReschedule: Boolean = false,
    ): AlarmReconciliationResult {
        val nowMilli = clock.millis()
        val previousState = syncStorage.load()
        val previousTracked = previousState.trackedAlarms
        val bandsById = allBandsInActiveYear.associateBy { it.id }

        // 1. Soll-Zustand exakt aus dem gültigen aktiven (nicht-archivierten) Datenpaket berechnen
        val desired = LinkedHashMap<String, ScheduledAlarmRecord>()
        if (activeYear != null && !isActiveYearArchived && reminderMinutes != -1 && isNotificationPermitted) {
            for (band in allBandsInActiveYear) {
                if (band.id !in favoriteEventIds) continue
                if (band.status == EventStatus.CANCELLED) continue
                val startTime = band.startTime ?: continue
                val endTime = band.endTime ?: continue
                if (!endTime.isAfter(startTime)) continue

                val startEpochMilli = startTime.atZone(FESTIVAL_ZONE).toInstant().toEpochMilli()
                val endEpochMilli = endTime.atZone(FESTIVAL_ZONE).toInstant().toEpochMilli()
                val triggerEpochMilli = startEpochMilli - (reminderMinutes * 60_000L)

                // Keine Alarme für vergangene Events oder bereits verstrichene Vorlaufzeit (keine Erinnerungsflut!)
                if (triggerEpochMilli <= nowMilli || endEpochMilli <= nowMilli) continue

                val effectiveStage = if (band.type == EventType.SIGNING) {
                    band.stage.ifBlank { "Autogrammstunde" }
                } else {
                    band.stage.ifBlank { "Bühne" }
                }

                desired[band.id] = ScheduledAlarmRecord(
                    eventId = band.id,
                    year = activeYear,
                    bandName = band.name,
                    stage = effectiveStage,
                    isSigning = band.type == EventType.SIGNING,
                    startEpochMilli = startEpochMilli,
                    endEpochMilli = endEpochMilli,
                    triggerEpochMilli = triggerEpochMilli,
                    minutesBefore = reminderMinutes,
                    isExact = isExactAlarmPermitted,
                    packageSequence = packageSequence,
                )
            }
        }

        val nextTracked = LinkedHashMap<String, ScheduledAlarmRecord>()
        val failedIds = mutableListOf<String>()
        val failureDetails = mutableListOf<String>()

        val adjustedTimeOrDayIds = mutableListOf<String>()
        val adjustedStageIds = mutableListOf<String>()
        val cancelledForBandCancellationIds = mutableListOf<String>()
        val newlyScheduledIds = mutableListOf<String>()
        val cancelledOtherIds = mutableListOf<String>()

        var scheduledCount = 0
        var updatedCount = 0
        var cancelledCount = 0
        var unchangedCount = 0

        // 2. Gezielte Stornierung aller nicht mehr gewünschten eigenen Alarme:
        //    (a) Zuvor getrackte Alarme, die nicht mehr in `desired` sind (inkl. entfernter Events, Absagen, Archivierung, Aus)
        //    (b) Bekannte Events aus `allBandsInActiveYear`, die nicht in `desired` sind (bereinigt auch Alarme vor Phase 09)
        val cancelTargetIds = LinkedHashSet<String>()
        for (trackedId in previousTracked.keys) {
            if (trackedId !in desired) {
                cancelTargetIds.add(trackedId)
            }
        }
        for (band in allBandsInActiveYear) {
            if (band.id !in desired) {
                cancelTargetIds.add(band.id)
            }
        }

        for (eventId in cancelTargetIds) {
            val wasTracked = previousTracked.containsKey(eventId)
            val band = bandsById[eventId]
            try {
                if (band != null) {
                    delegate.cancel(band)
                } else {
                    delegate.cancelByEventId(eventId)
                }
                if (wasTracked) {
                    cancelledCount++
                    if (band != null && band.status == EventStatus.CANCELLED && eventId in favoriteEventIds) {
                        cancelledForBandCancellationIds.add(eventId)
                    } else {
                        cancelledOtherIds.add(eventId)
                    }
                }
            } catch (t: Throwable) {
                failedIds.add(eventId)
                failureDetails.add("Stornierung für '$eventId' fehlgeschlagen: ${t.message ?: t.javaClass.simpleName}")
                // Falls Stornierung scheiterte, im Tracking behalten, damit Folgeabgleich sie erneut storniert
                previousTracked[eventId]?.let { nextTracked[eventId] = it }
            }
        }

        // 3. Einplanung / Aktualisierung aller gewünschten Alarme (strikt idempotent, mit monotoner Generation!)
        var nextGeneration = maxOf(
            previousState.nextAlarmGeneration,
            (previousTracked.values.maxOfOrNull { it.alarmGeneration } ?: 0L) + 1L,
        )

        for ((eventId, targetRecord) in desired) {
            val band = bandsById[eventId] ?: continue
            val existingRecord = previousTracked[eventId]

            if (!forceReschedule && existingRecord != null && isEquivalentSchedule(existingRecord, targetRecord)) {
                nextTracked[eventId] = targetRecord.copy(alarmGeneration = existingRecord.alarmGeneration)
                unchangedCount++
                continue
            }

            try {
                val timingChanged = existingRecord != null && (
                    existingRecord.triggerEpochMilli != targetRecord.triggerEpochMilli ||
                        existingRecord.startEpochMilli != targetRecord.startEpochMilli ||
                        existingRecord.endEpochMilli != targetRecord.endEpochMilli
                    )
                val stageChanged = existingRecord != null && existingRecord.stage != targetRecord.stage
                val assignedGeneration = nextGeneration++

                // Bei geänderter Zeit oder geändertem Tag alten Alarm gezielt vor Neuplanung stornieren
                if (timingChanged) {
                    delegate.cancel(band)
                }

                delegate.scheduleWithGeneration(
                    band = band,
                    triggerTimeEpochMilli = targetRecord.triggerEpochMilli,
                    minutesBefore = targetRecord.minutesBefore,
                    isExact = targetRecord.isExact,
                    alarmGeneration = assignedGeneration,
                )

                nextTracked[eventId] = targetRecord.copy(alarmGeneration = assignedGeneration)

                when {
                    existingRecord == null -> {
                        scheduledCount++
                        if (previousState.lastSyncedTargetKey != null) {
                            newlyScheduledIds.add(eventId)
                        }
                    }
                    timingChanged -> {
                        updatedCount++
                        adjustedTimeOrDayIds.add(eventId)
                    }
                    stageChanged -> {
                        updatedCount++
                        adjustedStageIds.add(eventId)
                    }
                    else -> {
                        updatedCount++
                    }
                }
            } catch (t: Throwable) {
                failedIds.add(eventId)
                failureDetails.add("Planung für '$eventId' fehlgeschlagen: ${t.message ?: t.javaClass.simpleName}")
                // Bewusst nicht als erfolgreich geplant markieren, damit der Folgeabgleich nachholt
            }
        }

        val nowIso = Instant.ofEpochMilli(nowMilli).toString()
        val hasFailures = failedIds.isNotEmpty()
        val errorSummary = if (hasFailures) {
            "Erinnerungen konnten noch nicht vollständig aktualisiert werden."
        } else {
            null
        }

        val nextState = AlarmSyncState(
            pendingSyncTargetKey = if (hasFailures) targetKey else null,
            lastSyncedTargetKey = if (hasFailures) previousState.lastSyncedTargetKey else targetKey,
            lastSyncedAtUtc = if (hasFailures) previousState.lastSyncedAtUtc else nowIso,
            lastSyncError = errorSummary,
            trackedAlarms = nextTracked,
            nextAlarmGeneration = nextGeneration,
        )

        val stateSaved = try {
            syncStorage.save(nextState)
        } catch (_: Throwable) {
            false
        }

        val overallSuccess = !hasFailures && stateSaved
        val finalError = when {
            hasFailures -> errorSummary
            !stateSaved -> "Erinnerungen konnten noch nicht vollständig aktualisiert werden (Statusspeicherung fehlgeschlagen)."
            else -> null
        }

        val impact = AlarmImpactSummary(
            adjustedTimeOrDayEventIds = adjustedTimeOrDayIds,
            adjustedStageEventIds = adjustedStageIds,
            cancelledForBandCancellationEventIds = cancelledForBandCancellationIds,
            newlyScheduledEventIds = newlyScheduledIds,
            cancelledForUnfavoriteOrOtherEventIds = cancelledOtherIds,
            failedEventIds = failedIds,
        )

        return AlarmReconciliationResult(
            success = overallSuccess,
            activeYear = activeYear,
            scheduledCount = scheduledCount,
            updatedCount = updatedCount,
            cancelledCount = cancelledCount,
            unchangedCount = unchangedCount,
            failedEventIds = failedIds,
            errorMessage = finalError,
            targetKey = targetKey,
            impactSummary = impact,
        )
    }

    private fun isEquivalentSchedule(a: ScheduledAlarmRecord, b: ScheduledAlarmRecord): Boolean {
        return a.eventId == b.eventId &&
            a.year == b.year &&
            a.bandName == b.bandName &&
            a.stage == b.stage &&
            a.isSigning == b.isSigning &&
            a.startEpochMilli == b.startEpochMilli &&
            a.endEpochMilli == b.endEpochMilli &&
            a.triggerEpochMilli == b.triggerEpochMilli &&
            a.minutesBefore == b.minutesBefore &&
            a.isExact == b.isExact
    }
}

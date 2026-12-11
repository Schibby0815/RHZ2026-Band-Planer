package com.rhz2026bandplaner.data

import com.rhz2026bandplaner.logic.FESTIVAL_ZONE
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class ChangeFilterCategory(val label: String) {
    ALL("Alle"),
    FAVORITES("Favoriten"),
    NEW_BANDS("Neue Bands"),
    CANCELLATIONS("Absagen & Ersatz"),
    SCHEDULE("Zeit / Tag / Bühne"),
    SIGNINGS("Autogrammstunden"),
    FESTIVAL_META("Festival & Status"),
}

data class DisplayChangeHistoryItem(
    val entry: ChangeLogEntry,
    val bandName: String,
    val categoryLabel: String,
    val formattedDate: String,
    val oldValueDisplay: String?,
    val newValueDisplay: String?,
    val isFavoriteAffected: Boolean,
    val targetEvent: FestivalBand?,
    val sourceLabel: String,
    val isPendingPreview: Boolean = false,
    val alarmStatusNote: String? = null,
)

/**
 * Aufbereitung, Deduplizierung, Filterung und Formatierung für die jahresbezogene Ansicht „Änderungen“.
 */
object ChangeHistoryHelper {

    private val germanDateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm 'Uhr'", Locale.GERMAN)

    fun formatGermanTimestamp(isoTimestamp: String?): String {
        if (isoTimestamp.isNullOrBlank()) return "Noch nicht erfolgt"
        return try {
            val instant = OffsetDateTime.parse(isoTimestamp).toInstant()
            instant.atZone(FESTIVAL_ZONE).format(germanDateTimeFormatter)
        } catch (_: Exception) {
            try {
                val instant = Instant.parse(isoTimestamp)
                instant.atZone(FESTIVAL_ZONE).format(germanDateTimeFormatter)
            } catch (_: Exception) {
                isoTimestamp
            }
        }
    }

    fun categoryLabelFor(type: ChangeType): String = when (type) {
        ChangeType.NEW_BAND -> "Neue Band"
        ChangeType.BAND_CANCELLED -> "Band abgesagt"
        ChangeType.REPLACEMENT_BAND -> "Bestätigte Ersatzband"
        ChangeType.DAY_SHIFT -> "Auftrittstag geändert"
        ChangeType.TIME_SHIFT -> "Uhrzeit geändert"
        ChangeType.STAGE_SHIFT -> "Bühne geändert"
        ChangeType.NEW_SIGNING -> "Neue Autogrammstunde"
        ChangeType.CANCELLED_SIGNING -> "Autogrammstunde abgesagt"
        ChangeType.FESTIVAL_DATE_CHANGE -> "Festival-Zeitraum geändert"
        ChangeType.PROGRAM_STATUS_CHANGE -> "Programmstatus geändert"
    }

    fun matchesFilter(item: DisplayChangeHistoryItem, filter: ChangeFilterCategory): Boolean = when (filter) {
        ChangeFilterCategory.ALL -> true
        ChangeFilterCategory.FAVORITES -> item.isFavoriteAffected
        ChangeFilterCategory.NEW_BANDS -> item.entry.type == ChangeType.NEW_BAND
        ChangeFilterCategory.CANCELLATIONS -> item.entry.type == ChangeType.BAND_CANCELLED ||
            item.entry.type == ChangeType.REPLACEMENT_BAND
        ChangeFilterCategory.SCHEDULE -> item.entry.type == ChangeType.DAY_SHIFT ||
            item.entry.type == ChangeType.TIME_SHIFT ||
            item.entry.type == ChangeType.STAGE_SHIFT
        ChangeFilterCategory.SIGNINGS -> item.entry.type == ChangeType.NEW_SIGNING ||
            item.entry.type == ChangeType.CANCELLED_SIGNING
        ChangeFilterCategory.FESTIVAL_META -> item.entry.type == ChangeType.FESTIVAL_DATE_CHANGE ||
            item.entry.type == ChangeType.PROGRAM_STATUS_CHANGE
    }

    /**
     * Dedupliziert Einträge streng anhand von [ChangeLogEntry.changeId], filtert auf das gewünschte Festivaljahr,
     * sortiert neueste Änderungen zuerst und markiert betroffene eigene Favoriten.
     */
    fun buildHistoryForYear(
        selectedYear: Int,
        activeChangelog: List<ChangeLogEntry>,
        pendingChangelog: List<ChangeLogEntry> = emptyList(),
        bandsInYear: List<FestivalBand>,
        allBandNamesById: Map<String, String> = emptyMap(),
        favoriteEventIdsInYear: Set<String>,
        isArchivedYear: Boolean = false,
        reminderMinutes: Int = 5,
    ): List<DisplayChangeHistoryItem> {
        val festivalId = "rhz-$selectedYear"
        val eventsById = bandsInYear.associateBy { it.id }
        val eventsByBandId = bandsInYear.groupBy { it.bandId }
        val favoriteBandIds = bandsInYear
            .filter { favoriteEventIdsInYear.contains(it.id) && it.bandId.isNotBlank() }
            .map { it.bandId }
            .toSet()

        val activeIds = activeChangelog.map { it.changeId }.toSet()

        // Strikte Deduplizierung über changeId (aktiv hat Vorrang, neue noch nicht übernommene werden als Vorschau markiert)
        val mergedById = LinkedHashMap<String, Pair<ChangeLogEntry, Boolean>>()
        for (entry in activeChangelog) {
            if (entry.festivalId == festivalId) {
                mergedById.putIfAbsent(entry.changeId, Pair(entry, false))
            }
        }
        for (entry in pendingChangelog) {
            if (entry.festivalId == festivalId && entry.changeId !in activeIds) {
                mergedById.putIfAbsent(entry.changeId, Pair(entry, true))
            }
        }

        val sorted = mergedById.values.sortedWith(
            compareByDescending<Pair<ChangeLogEntry, Boolean>> { parseEpochMillisSafe(it.first.timestamp) }
                .thenByDescending { it.first.dataVersion }
                .thenBy { it.first.changeId }
        )

        return sorted.map { (entry, isPending) ->
            val directEvent = entry.eventId?.let { eventsById[it] }
            val fallbackEvent = if (directEvent == null && entry.bandId != null) {
                eventsByBandId[entry.bandId]?.firstOrNull { it.type == EventType.BAND }
                    ?: eventsByBandId[entry.bandId]?.firstOrNull()
            } else null
            val targetEvent = directEvent ?: fallbackEvent

            val resolvedBandName = when {
                targetEvent != null -> targetEvent.name.removeSuffix(" (Signing)")
                entry.bandId != null && allBandNamesById.containsKey(entry.bandId) -> allBandNamesById.getValue(entry.bandId)
                entry.bandId != null -> entry.bandId.removePrefix("band_").replace("_", " ")
                    .replaceFirstChar { it.uppercase(Locale.GERMAN) }
                else -> "ROCKHARZ $selectedYear"
            }

            val isFavAffected = (entry.eventId != null && favoriteEventIdsInYear.contains(entry.eventId)) ||
                (entry.bandId != null && favoriteBandIds.contains(entry.bandId))

            val sourceLabel = entry.source?.sourceName?.takeIf { it.isNotBlank() }
                ?: "Offizielle ROCKHARZ-Datenquelle"

            val alarmNote = computeAlarmStatusNote(
                entry = entry,
                isFavoriteAffected = isFavAffected,
                isPending = isPending,
                isArchivedYear = isArchivedYear,
                reminderMinutes = reminderMinutes,
            )

            DisplayChangeHistoryItem(
                entry = entry,
                bandName = resolvedBandName,
                categoryLabel = categoryLabelFor(entry.type),
                formattedDate = formatGermanTimestamp(entry.timestamp),
                oldValueDisplay = entry.oldValue?.takeIf { it.isNotBlank() },
                newValueDisplay = entry.newValue?.takeIf { it.isNotBlank() },
                isFavoriteAffected = isFavAffected,
                targetEvent = targetEvent,
                sourceLabel = sourceLabel,
                isPendingPreview = isPending,
                alarmStatusNote = alarmNote,
            )
        }
    }

    private fun computeAlarmStatusNote(
        entry: ChangeLogEntry,
        isFavoriteAffected: Boolean,
        isPending: Boolean,
        isArchivedYear: Boolean,
        reminderMinutes: Int,
    ): String? {
        if (entry.type == ChangeType.REPLACEMENT_BAND) {
            return "Ersatzband getrennt geführt – keine automatische Favoriten- oder Erinnerungsübernahme."
        }
        if (isArchivedYear || !isFavoriteAffected || reminderMinutes == -1) return null

        return when (entry.type) {
            ChangeType.TIME_SHIFT, ChangeType.DAY_SHIFT -> if (isPending) {
                "Erinnerung wird nach Übernahme an die neue Auftrittszeit angepasst."
            } else {
                "Erinnerung wurde an die neue Auftrittszeit angepasst."
            }
            ChangeType.STAGE_SHIFT -> if (isPending) {
                "Erinnerung wird nach Übernahme an die neue Bühne angepasst."
            } else {
                "Erinnerung wurde an die neue Bühne angepasst."
            }
            ChangeType.BAND_CANCELLED, ChangeType.CANCELLED_SIGNING -> if (isPending) {
                "Erinnerung wird nach Übernahme wegen Bandabsage deaktiviert."
            } else {
                "Erinnerung wegen Bandabsage deaktiviert."
            }
            else -> null
        }
    }

    private fun parseEpochMillisSafe(iso: String): Long {
        return try {
            OffsetDateTime.parse(iso).toInstant().toEpochMilli()
        } catch (_: Exception) {
            try {
                Instant.parse(iso).toEpochMilli()
            } catch (_: Exception) {
                0L
            }
        }
    }
}

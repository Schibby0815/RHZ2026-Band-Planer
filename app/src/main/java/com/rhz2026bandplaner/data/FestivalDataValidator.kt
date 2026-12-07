package com.rhz2026bandplaner.data

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException
import java.util.zip.CRC32

sealed class ValidationResult {
    data class Success(val warnings: List<String> = emptyList()) : ValidationResult()
    data class Error(val errors: List<String>, val warnings: List<String> = emptyList()) : ValidationResult()
}

data class FavoritesMigrationResult(
    val migratedFavoriteIds: Set<String>,
    val unknownIds: List<String> = emptyList(),
    val conflictingIds: List<String> = emptyList(),
    val isFullySuccessful: Boolean = unknownIds.isEmpty() && conflictingIds.isEmpty(),
)

object FestivalDataValidator {
    fun validate(
        yearData: FestivalYearData,
        bands: List<Band>,
        events: List<FestivalEvent>,
        themePresets: List<ThemePreset> = emptyList(),
    ): ValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        // 1. Validierung des FestivalJahres (yearData)
        if (yearData.festivalId.isBlank()) {
            errors.add("FestivalYearData: 'festivalId' darf nicht leer sein.")
        }
        if (yearData.year <= 2000 || yearData.year > 2100) {
            errors.add("FestivalYearData: Ungültiges Festivaljahr '${yearData.year}'.")
        }
        if (!yearData.festivalId.contains(yearData.year.toString())) {
            warnings.add("FestivalYearData: 'festivalId' (${yearData.festivalId}) enthält nicht das Jahr (${yearData.year}).")
        }

        // Zeitzonen-Prüfung
        try {
            ZoneId.of(yearData.timeZone)
        } catch (_: Exception) {
            errors.add("FestivalYearData: Ungültige Zeitzone '${yearData.timeZone}'.")
        }

        // Datumsformat- & Bereichs-Prüfung
        var startDateParsed: LocalDate? = null
        var endDateParsed: LocalDate? = null

        if (yearData.startDate != null) {
            try {
                startDateParsed = LocalDate.parse(yearData.startDate)
            } catch (_: DateTimeParseException) {
                errors.add("FestivalYearData: Ungültiges 'startDate' Format '${yearData.startDate}' (Erwartet: YYYY-MM-DD).")
            }
        }

        if (yearData.endDate != null) {
            try {
                endDateParsed = LocalDate.parse(yearData.endDate)
            } catch (_: DateTimeParseException) {
                errors.add("FestivalYearData: Ungültiges 'endDate' Format '${yearData.endDate}' (Erwartet: YYYY-MM-DD).")
            }
        }

        if (startDateParsed != null && endDateParsed != null) {
            if (endDateParsed.isBefore(startDateParsed)) {
                errors.add("FestivalYearData: 'endDate' ($endDateParsed) liegt vor 'startDate' ($startDateParsed).")
            }
        }

        // Theme-Preset Referenz prüfen
        if (yearData.themePresetId != null && themePresets.isNotEmpty()) {
            val validThemeIds = themePresets.map { it.themeId }.toSet()
            if (!validThemeIds.contains(yearData.themePresetId)) {
                errors.add("FestivalYearData: 'themePresetId' (${yearData.themePresetId}) existiert nicht in den geladenen Themes.")
            }
        }

        // 2. Eindeutige Band-IDs & Band-Pflichtfelder
        val bandIdCounts = bands.groupingBy { it.bandId }.eachCount()
        bandIdCounts.filter { it.value > 1 }.forEach { (id, count) ->
            errors.add("Doppelte Band-ID gefunden: '$id' ($count Mal vorhanden)")
        }

        for (band in bands) {
            if (band.bandId.isBlank()) {
                errors.add("Band mit leerer 'bandId' gefunden.")
            }
            if (band.name.isBlank()) {
                errors.add("Band '${band.bandId}' hat einen leeren Namen.")
            }
            if (band.countryCode != null && band.countryCode.length != 2) {
                warnings.add("Band '${band.bandId}': Ungültiger ISO-2 Ländercode '${band.countryCode}'.")
            }
        }

        // 3. Eindeutige Event-IDs & Event-Pflichtfelder
        val eventIdCounts = events.groupingBy { it.eventId }.eachCount()
        eventIdCounts.filter { it.value > 1 }.forEach { (id, count) ->
            errors.add("Doppelte Event-ID gefunden: '$id' ($count Mal vorhanden)")
        }

        // Gleichnamige Bands ohne Disambiguierung
        val bandNameCounts = bands.groupingBy { it.name.lowercase().trim() }.eachCount()
        bandNameCounts.filter { it.value > 1 }.forEach { (name, count) ->
            warnings.add("Gleichnamige Bands gefunden: '$name' ($count Bands haben denselben Namen)")
        }

        val validBandIds = bands.map { it.bandId }.toSet()
        val validEventIds = events.map { it.eventId }.toSet()

        // Prüfung der Listen in FestivalYearData
        for (bId in yearData.bandIds) {
            if (!validBandIds.contains(bId)) {
                errors.add("FestivalYearData.bandIds enthält eine nicht existierende Band-ID: '$bId'")
            }
        }
        for (eId in yearData.eventIds) {
            if (!validEventIds.contains(eId)) {
                errors.add("FestivalYearData.eventIds enthält eine nicht existierende Event-ID: '$eId'")
            }
        }

        // 4. Band-Referenzen & Status-Integrität in Events prüfen
        val replacementGraph = mutableMapOf<String, String>()

        for (event in events) {
            if (event.eventId.isBlank()) {
                errors.add("Event mit leerer 'eventId' gefunden.")
            }
            if (!validBandIds.contains(event.bandId)) {
                errors.add("Event '${event.eventId}' referenziert eine nicht existierende Band-ID: '${event.bandId}'")
            }
            if (event.festivalId != yearData.festivalId) {
                errors.add("Event '${event.eventId}' gehört zu Festival '${event.festivalId}', erwartet wurde '${yearData.festivalId}'")
            }

            // Start- und Endzeitpunkte prüfen
            if (event.startTime != null && event.endTime != null) {
                if (!event.endTime.isAfter(event.startTime)) {
                    errors.add("Event '${event.eventId}': Endzeit (${event.endTime}) muss nach der Startzeit (${event.startTime}) liegen")
                }
            }

            // Status-Konsistenz
            if (event.status == EventStatus.SCHEDULED && (event.startTime == null || event.endTime == null)) {
                warnings.add("Event '${event.eventId}' ist als SCHEDULED markiert, hat aber unvollständige Zeiten.")
            }

            // Ersatz-Event Referenz prüfen
            if (event.replacedEventId != null) {
                if (event.replacedEventId == event.eventId) {
                    errors.add("Event '${event.eventId}' referenziert sich selbst als Ersatz-Event (Selbstreferenz!).")
                } else if (!validEventIds.contains(event.replacedEventId)) {
                    errors.add("Event '${event.eventId}' referenziert ein nicht existierendes Ersatz-Event: '${event.replacedEventId}'")
                } else {
                    replacementGraph[event.eventId] = event.replacedEventId
                }
            }
        }

        // Zyklische Ersatz-Event-Links erkennen (z.B. A -> B -> A)
        for ((node, target) in replacementGraph) {
            var curr: String? = target
            val visited = mutableSetOf(node)
            while (curr != null) {
                if (visited.contains(curr)) {
                    errors.add("Zyklische Ersatz-Event-Verknüpfung erkannt bei Event '$node'!")
                    break
                }
                visited.add(curr)
                curr = replacementGraph[curr]
            }
        }

        return if (errors.isNotEmpty()) {
            ValidationResult.Error(errors = errors, warnings = warnings)
        } else {
            ValidationResult.Success(warnings = warnings)
        }
    }
}

object StableIdGenerator {
    fun generateBandId(name: String, disambiguation: String? = null): String {
        val slug = name.lowercase()
            .replace("ä", "ae")
            .replace("ö", "oe")
            .replace("ü", "ue")
            .replace("ß", "ss")
            .replace(Regex("[^a-z0-9]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')

        return if (!disambiguation.isNullOrBlank()) {
            val disSlug = disambiguation.lowercase().replace(Regex("[^a-z0-9]"), "_").trim('_')
            "band_${slug}_$disSlug"
        } else {
            "band_$slug"
        }
    }

    fun generateEventId(
        festivalId: String,
        bandId: String,
        type: EventType,
        index: Int = 1,
    ): String {
        val typeSlug = if (type == EventType.SIGNING) "sig" else "live"
        val festSlug = festivalId.lowercase().replace(Regex("[^a-z0-9]"), "_")
        return "evt_${festSlug}_${bandId}_${typeSlug}_$index"
    }

    /**
     * Berechnet eine Kandidaten-ID über CRC32. Hinweis: Raw-CRC32 allein ist nicht kollisionsfrei!
     * Die Kollisionsfreiheit wird durch AlarmIdRegistry.getOrCreateAlarmId() via Registratur garantiert.
     */
    fun computeCandidateNotificationId(eventId: String): Int {
        val crc = CRC32()
        crc.update(eventId.toByteArray(Charsets.UTF_8))
        val candidate = (crc.value and 0x7FFFFFFF).toInt()
        return if (candidate <= 0) 1001 else candidate
    }
}

object FavoritesMigrationHelper {

    /**
     * Vollständiges Mapping aller 96 tatsächlichen 2026er Alt-Events aus `rockharz2026Bands`.
     * 56 Konzerte ("1".."56") + 40 Autogrammstunden ("sig_1".."sig_40").
     */
    val legacyToNewEventIdMap: Map<String, String> by lazy {
        val map = mutableMapOf<String, String>()
        val bandTypeCounts = mutableMapOf<Pair<String, EventType>, Int>()

        for (band in rockharz2026Bands) {
            val bandId = StableIdGenerator.generateBandId(band.name)
            val key = Pair(bandId, band.type)
            val index = (bandTypeCounts[key] ?: 0) + 1
            bandTypeCounts[key] = index

            val newEventId = StableIdGenerator.generateEventId("rhz-2026", bandId, band.type, index)
            map[band.id] = newEventId
        }
        map
    }

    fun migrateFavorites(
        legacyFavoriteIds: Set<String>,
        validNewEventIds: Set<String> = emptySet(),
    ): FavoritesMigrationResult {
        val migrated = mutableSetOf<String>()
        val unknown = mutableListOf<String>()
        val conflicts = mutableListOf<String>()

        for (legacyId in legacyFavoriteIds) {
            val newId = legacyToNewEventIdMap[legacyId]
            if (newId != null) {
                migrated.add(newId)
            } else if (validNewEventIds.contains(legacyId) || (validNewEventIds.isEmpty() && legacyId.startsWith("evt_rhz_2026_"))) {
                // Bereits neu migrierte valide ID
                migrated.add(legacyId)
            } else {
                unknown.add(legacyId)
            }
        }

        return FavoritesMigrationResult(
            migratedFavoriteIds = migrated,
            unknownIds = unknown,
            conflictingIds = conflicts,
        )
    }
}

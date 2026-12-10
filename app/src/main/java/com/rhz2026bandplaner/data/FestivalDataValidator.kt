package com.rhz2026bandplaner.data

import com.rhz2026bandplaner.logic.FESTIVAL_ZONE
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException
import java.util.Collections
import java.util.zip.CRC32

sealed class ValidationResult {
    data class Success(val warnings: List<String> = emptyList()) : ValidationResult()
    data class Error(val errors: List<String>, val warnings: List<String> = emptyList()) : ValidationResult()
}

data class FavoritesMigrationResult(
    val migratedFavoriteIds: Set<String>,
    val unknownIds: List<String> = emptyList(),
    val conflictingIds: List<String> = emptyList(),
    val conflictCandidates: Map<String, List<String>> = emptyMap(),
    val isFullySuccessful: Boolean = unknownIds.isEmpty() && conflictingIds.isEmpty(),
)

object FestivalDataValidator {

    const val FESTIVAL_DAY_BOUNDARY_HOUR: Int = 6

    fun calculateFestivalBoundaries(
        startDateStr: String?,
        endDateStr: String?,
        year: Int,
    ): Pair<LocalDateTime?, LocalDateTime?> {
        val startParsed = try {
            startDateStr?.let { LocalDate.parse(it) }?.takeIf { it.year == year }
        } catch (_: Exception) {
            null
        }
        val endParsed = try {
            endDateStr?.let { LocalDate.parse(it) }?.takeIf { it.year == year }
        } catch (_: Exception) {
            null
        }

        val festStart = startParsed?.atTime(FESTIVAL_DAY_BOUNDARY_HOUR, 0)
        val festEnd = endParsed?.plusDays(1)?.atTime(FESTIVAL_DAY_BOUNDARY_HOUR, 0)
        return Pair(festStart, festEnd)
    }

    fun deriveFestivalDay(startTime: LocalDateTime): LocalDate {
        return if (startTime.hour < FESTIVAL_DAY_BOUNDARY_HOUR) {
            startTime.toLocalDate().minusDays(1)
        } else {
            startTime.toLocalDate()
        }
    }

    fun validate(
        yearData: FestivalYearData,
        bands: List<Band>,
        events: List<FestivalEvent>,
        themePresets: List<ThemePreset> = emptyList(),
        strictMode: Boolean = false,
        registry: CentralIdRegistry? = null,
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

        val expectedFestivalId = "rhz-${yearData.year}"
        if (strictMode && yearData.festivalId != expectedFestivalId) {
            errors.add("FestivalYearData: 'festivalId' '${yearData.festivalId}' passt im strictMode nicht zum Festivaljahr ${yearData.year} (Erwartet: '$expectedFestivalId').")
        } else if (!yearData.festivalId.contains(yearData.year.toString())) {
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
                if (startDateParsed.year != yearData.year) {
                    errors.add("FestivalYearData: 'startDate' ($startDateParsed) gehört nicht zum Festivaljahr ${yearData.year}.")
                }
            } catch (_: DateTimeParseException) {
                errors.add("FestivalYearData: Ungültiges 'startDate' Format '${yearData.startDate}' (Erwartet: YYYY-MM-DD).")
            }
        }

        if (yearData.endDate != null) {
            try {
                endDateParsed = LocalDate.parse(yearData.endDate)
                if (endDateParsed.year != yearData.year) {
                    errors.add("FestivalYearData: 'endDate' ($endDateParsed) gehört nicht zum Festivaljahr ${yearData.year}.")
                }
            } catch (_: DateTimeParseException) {
                errors.add("FestivalYearData: Ungültiges 'endDate' Format '${yearData.endDate}' (Erwartet: YYYY-MM-DD).")
            }
        }

        if (startDateParsed != null && endDateParsed != null) {
            if (endDateParsed.isBefore(startDateParsed)) {
                errors.add("FestivalYearData: 'endDate' ($endDateParsed) liegt vor 'startDate' ($startDateParsed).")
            }
        }

        val (festivalStart, festivalEnd) = calculateFestivalBoundaries(yearData.startDate, yearData.endDate, yearData.year)

        // StrictMode: Leere Band-Liste in yearData ablehnen
        if (strictMode && yearData.bandIds.isEmpty() && bands.isNotEmpty()) {
            errors.add("FestivalYearData: 'bandIds' darf im strictMode nicht leer sein, wenn Bands geladen sind.")
        }

        // StrictMode: Registry-Erfordernis für strikten Importpfad
        if (strictMode && registry == null) {
            errors.add("Importbestand im strictMode erfordert ein gültiges CentralIdRegistry.")
        }

        // Doppelte IDs in FestivalYearData.bandIds & eventIds prüfen
        val duplicateBandIdsInYear = yearData.bandIds.groupingBy { it }.eachCount().filter { it.value > 1 }
        duplicateBandIdsInYear.forEach { (id, count) ->
            errors.add("Doppelte Band-ID '$id' ($count Mal) in FestivalYearData.bandIds gefunden.")
        }

        val duplicateEventIdsInYear = yearData.eventIds.groupingBy { it }.eachCount().filter { it.value > 1 }
        duplicateEventIdsInYear.forEach { (id, count) ->
            errors.add("Doppelte Event-ID '$id' ($count Mal) in FestivalYearData.eventIds gefunden.")
        }

        // Theme-Preset Referenz & Unikatsprüfung
        val duplicateThemeIds = themePresets.map { it.themeId }.groupingBy { it }.eachCount().filter { it.value > 1 }
        duplicateThemeIds.forEach { (id, count) ->
            errors.add("Doppelte Theme-ID '$id' ($count Mal) in themePresets gefunden.")
        }

        for (preset in themePresets) {
            if (preset.themeId.isBlank()) {
                errors.add("ThemePreset mit leerer 'themeId' gefunden.")
            }
        }

        if (yearData.themePresetId != null) {
            val preset = themePresets.find { it.themeId == yearData.themePresetId }
            if (preset == null) {
                errors.add("FestivalYearData: 'themePresetId' (${yearData.themePresetId}) existiert nicht in den geladenen Themes.")
            } else if (preset.festivalYearRef != null && preset.festivalYearRef != yearData.year) {
                if (strictMode) {
                    errors.add("FestivalYearData: Referenziertes ThemePreset '${preset.themeId}' hat Jahr ${preset.festivalYearRef}, erwartet wurde ${yearData.year}.")
                } else {
                    warnings.add("ThemePreset '${preset.themeId}' verweist auf Jahr ${preset.festivalYearRef}, erwartet wurde ${yearData.year}.")
                }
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
        val yearBandIdsSet = yearData.bandIds.toSet()
        val yearEventIdsSet = yearData.eventIds.toSet()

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

        // Nicht zugeordnete Events prüfen
        for (e in events) {
            if (!yearEventIdsSet.contains(e.eventId)) {
                if (strictMode) {
                    errors.add("Event '${e.eventId}' ist geladen, aber nicht in FestivalYearData.eventIds enthalten.")
                } else {
                    warnings.add("Event '${e.eventId}' ist geladen, aber nicht in FestivalYearData.eventIds enthalten.")
                }
            }
            if (e.bandId.isNotBlank() && yearBandIdsSet.isNotEmpty() && !yearBandIdsSet.contains(e.bandId)) {
                if (strictMode) {
                    errors.add("Event '${e.eventId}' verweist auf Band '${e.bandId}', die nicht in FestivalYearData.bandIds gelistet ist.")
                }
            } else if (e.bandId.isNotBlank() && yearBandIdsSet.isEmpty() && strictMode) {
                errors.add("Event '${e.eventId}' verweist auf Band '${e.bandId}', aber FestivalYearData.bandIds ist leer.")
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

            // Start- und Endzeitpunkte unabhängig voneinander prüfen
            if (event.startTime != null && event.endTime != null) {
                if (!event.endTime.isAfter(event.startTime)) {
                    errors.add("Event '${event.eventId}': Endzeit (${event.endTime}) muss nach der Startzeit (${event.startTime}) liegen")
                }
            }

            // Gemeinsame Festivalzeitraum-Prüfung für Startzeit & Endzeit
            if (event.startTime != null) {
                if (festivalStart != null && event.startTime.isBefore(festivalStart)) {
                    errors.add("Event '${event.eventId}': Startzeit (${event.startTime}) liegt vor Festivalstart ($festivalStart).")
                }
                if (festivalEnd != null && (event.startTime.isAfter(festivalEnd) || event.startTime.isEqual(festivalEnd))) {
                    errors.add("Event '${event.eventId}': Startzeit (${event.startTime}) liegt an oder nach der Festivalendegrenze ($festivalEnd).")
                }
            }

            if (event.endTime != null) {
                if (festivalStart != null && event.endTime.isBefore(festivalStart)) {
                    errors.add("Event '${event.eventId}': Endzeit (${event.endTime}) liegt vor Festivalstart ($festivalStart).")
                }
                if (festivalEnd != null && event.endTime.isAfter(festivalEnd)) {
                    errors.add("Event '${event.eventId}': Endzeit (${event.endTime}) reicht über die Festivalendegrenze ($festivalEnd) hinaus.")
                }
            }

            // dayDate Konsistenzprüfung mit exakter 06:00-Uhr-Festivaltagesgrenze & Kalenderjahr-Prüfung
            if (event.dayDate != null) {
                val parsedDayDate = try {
                    LocalDate.parse(event.dayDate)
                } catch (_: DateTimeParseException) {
                    errors.add("Event '${event.eventId}': Ungültiges dayDate Format '${event.dayDate}'.")
                    null
                }

                if (parsedDayDate != null) {
                    if (parsedDayDate.year != yearData.year) {
                        errors.add("Event '${event.eventId}': dayDate (${event.dayDate}) gehört nicht zum Festivaljahr ${yearData.year}.")
                    }
                    if (startDateParsed != null && parsedDayDate.isBefore(startDateParsed)) {
                        errors.add("Event '${event.eventId}': dayDate (${event.dayDate}) liegt vor Festivalstart ($startDateParsed).")
                    }
                    if (endDateParsed != null && parsedDayDate.isAfter(endDateParsed)) {
                        errors.add("Event '${event.eventId}': dayDate (${event.dayDate}) liegt nach Festivalende ($endDateParsed).")
                    }

                    if (event.startTime != null) {
                        val expectedDayDate = deriveFestivalDay(event.startTime)
                        if (parsedDayDate != expectedDayDate) {
                            errors.add("Event '${event.eventId}': Widerspruch zwischen dayDate (${event.dayDate}) und startTime (${event.startTime}). Erwarteter Festivaltag: $expectedDayDate.")
                        }
                    }
                }
            }

            // Status-Konsistenz: Bei FULL_RUNNING_ORDER dürfen aktive Events keine unvollständigen Zeiten/Bühnen haben
            if (yearData.programStatus == ProgramStatus.FULL_RUNNING_ORDER) {
                if (event.status != EventStatus.CANCELLED &&
                    (event.startTime == null || event.endTime == null || event.stage.isNullOrBlank())
                ) {
                    errors.add("Event '${event.eventId}': Bei FULL_RUNNING_ORDER müssen Startzeit, Endzeit und Bühne angegeben sein.")
                }
            } else {
                if (event.status == EventStatus.SCHEDULED && (event.startTime == null || event.endTime == null)) {
                    warnings.add("Event '${event.eventId}' ist als SCHEDULED markiert, hat aber unvollständige Zeiten.")
                }
            }

            // Ersatz-Event Referenz
            if (event.replacedEventId != null) {
                val targetEvent = events.find { it.eventId == event.replacedEventId }
                if (strictMode) {
                    if (event.status != EventStatus.CANCELLED) {
                        errors.add("Event '${event.eventId}': replacedEventId darf im strictMode nur bei CANCELLED-Events gesetzt sein (aktueller Status: ${event.status}).")
                    }
                } else {
                    if (event.status != EventStatus.CANCELLED) {
                        if (targetEvent != null && targetEvent.status == EventStatus.CANCELLED) {
                            warnings.add("Event '${event.eventId}': Umgekehrte Ersatzreferenz bei nicht abgesagtem Event erkannt.")
                        } else {
                            errors.add("Event '${event.eventId}': Unzulässige Ersatzreferenz zwischen zwei nicht abgesagten Events.")
                        }
                    }
                }

                if (event.replacedEventId == event.eventId) {
                    errors.add("Event '${event.eventId}' referenziert sich selbst als Ersatz-Event (Selbstreferenz!).")
                } else if (!validEventIds.contains(event.replacedEventId)) {
                    errors.add("Event '${event.eventId}' referenziert ein nicht existierendes Ersatz-Event: '${event.replacedEventId}'")
                } else {
                    if (targetEvent != null && targetEvent.festivalId != yearData.festivalId) {
                        errors.add("Event '${event.eventId}': Festivalübergreifendes Ersatz-Event '${event.replacedEventId}' (${targetEvent.festivalId}) ist unzulässig.")
                    }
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

        // 5. CentralIdRegistry Mismatch-Prüfung (falls Registry übergeben)
        if (registry != null) {
            val regEvents = registry.getAllEvents().associateBy { it.eventId }
            val regBands = registry.getAllBands().associateBy { it.bandId }

            // Sämtliche in yearData.bandIds gelisteten Bands gegen das Registry verifizieren
            for (bId in yearData.bandIds) {
                if (!regBands.containsKey(bId) && strictMode) {
                    errors.add("FestivalYearData.bandIds: Band '$bId' existiert nicht im CentralIdRegistry.")
                }
            }

            for (event in events) {
                val regEvt = regEvents[event.eventId]
                if (regEvt != null) {
                    if (regEvt.bandId != event.bandId) {
                        errors.add("Event '${event.eventId}': Verweist auf Band '${event.bandId}', im CentralIdRegistry jedoch auf '${regEvt.bandId}'.")
                    }
                    if (regEvt.type != event.type) {
                        errors.add("Event '${event.eventId}': Hat den Typ '${event.type}', im CentralIdRegistry jedoch '${regEvt.type}'.")
                    }
                    if (regEvt.festivalId != event.festivalId) {
                        errors.add("Event '${event.eventId}': Gehört zu Festival '${event.festivalId}', im CentralIdRegistry jedoch zu '${regEvt.festivalId}'.")
                    }
                } else if (strictMode) {
                    errors.add("Event '${event.eventId}': Existiert nicht im CentralIdRegistry.")
                }

                if (event.bandId.isNotBlank() && !regBands.containsKey(event.bandId) && strictMode) {
                    errors.add("Event '${event.eventId}': Referenzierte Band '${event.bandId}' existiert nicht im CentralIdRegistry.")
                }
            }
        }

        return if (errors.isNotEmpty()) {
            ValidationResult.Error(errors = errors, warnings = warnings)
        } else {
            ValidationResult.Success(warnings = warnings)
        }
    }

    /**
     * Kontextbezogene, UI-unabhängige Prüfung der Alarmberechtigung eines Events.
     * Nutzt dieselbe gemeinsame Validierungslogik wie [validate].
     */
    fun isEventAlarmSchedulableContextually(
        event: FestivalEvent,
        yearData: FestivalYearData,
        reminderMinutes: Int,
        clock: Clock = Clock.system(FESTIVAL_ZONE),
        bands: List<Band>? = null,
        events: List<FestivalEvent>? = null,
    ): Boolean {
        if (yearData.programStatus == ProgramStatus.ARCHIVED) return false
        if (reminderMinutes !in listOf(5, 10, 15, 30)) return false
        if (event.status == EventStatus.CANCELLED) return false
        if (event.startTime == null || event.endTime == null) return false
        if (!event.endTime.isAfter(event.startTime)) return false

        val expectedFestivalId = "rhz-${yearData.year}"
        if (yearData.festivalId != expectedFestivalId || event.festivalId != expectedFestivalId) return false

        if (yearData.bandIds.isEmpty() || yearData.eventIds.isEmpty()) return false
        if (!yearData.bandIds.contains(event.bandId)) return false
        if (!yearData.eventIds.contains(event.eventId)) return false

        if (bands != null) {
            if (bands.isEmpty()) return false
            if (bands.map { it.bandId }.toSet().size != bands.size) return false
            if (bands.none { it.bandId == event.bandId }) return false
        }

        if (events != null) {
            if (events.isEmpty()) return false
            if (events.map { it.eventId }.toSet().size != events.size) return false
            val matchingEvts = events.filter { it.eventId == event.eventId }
            if (matchingEvts.size != 1) return false
            val matchingEvt = matchingEvts.first()
            if (matchingEvt != event) return false
        }

        val zoneId = try {
            ZoneId.of(yearData.timeZone)
        } catch (_: Exception) {
            return false
        }

        // Für Alarmfreigabe müssen beide Festivalgrenzen bekannt, gültig und im selben Jahr sein
        val startDateStr = yearData.startDate ?: return false
        val endDateStr = yearData.endDate ?: return false

        val startDateParsed = try { LocalDate.parse(startDateStr) } catch (_: Exception) { return false }
        val endDateParsed = try { LocalDate.parse(endDateStr) } catch (_: Exception) { return false }

        if (startDateParsed.year != yearData.year || endDateParsed.year != yearData.year) return false
        if (endDateParsed.isBefore(startDateParsed)) return false

        val (festivalStart, festivalEnd) = calculateFestivalBoundaries(startDateStr, endDateStr, yearData.year)
        if (festivalStart == null || festivalEnd == null) return false

        if (event.startTime.isBefore(festivalStart) || event.startTime.isAfter(festivalEnd) || event.startTime.isEqual(festivalEnd)) return false
        if (event.endTime.isBefore(festivalStart) || event.endTime.isAfter(festivalEnd)) return false

        // dayDate Konsistenzprüfung
        if (event.dayDate != null) {
            val parsedDayDate = try { LocalDate.parse(event.dayDate) } catch (_: Exception) { return false }
            if (parsedDayDate.year != yearData.year) return false
            val expectedDayDate = deriveFestivalDay(event.startTime)
            if (parsedDayDate != expectedDayDate) return false
        }

        // Zeitzonen-Umstellung Prüfung (Spring forward gap & Fall back ambiguity für Start & Ende)
        val rules = zoneId.rules
        val localStart = event.startTime
        val localEnd = event.endTime

        val transStart = rules.getTransition(localStart)
        if (transStart != null && transStart.isGap) return false
        val offsetsStart = rules.getValidOffsets(localStart)
        if (offsetsStart.size > 1) return false

        val transEnd = rules.getTransition(localEnd)
        if (transEnd != null && transEnd.isGap) return false
        val offsetsEnd = rules.getValidOffsets(localEnd)
        if (offsetsEnd.size > 1) return false

        val zonedStart = localStart.atZone(zoneId)
        val zonedEnd = localEnd.atZone(zoneId)
        if (!zonedEnd.toInstant().isAfter(zonedStart.toInstant())) return false

        val triggerTimeEpochMilli = zonedStart.toInstant().toEpochMilli() - (reminderMinutes * 60 * 1000L)
        return triggerTimeEpochMilli > clock.millis()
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

    fun computeCandidateNotificationId(eventId: String): Int {
        val crc = CRC32()
        crc.update(eventId.toByteArray(Charsets.UTF_8))
        val candidate = (crc.value and 0x7FFFFFFF).toInt()
        return if (candidate <= 0) 1001 else candidate
    }
}

data class MappingValidationEntry(
    val legacyEventId: String,
    val newEventId: String,
    val bandId: String,
    val cleanedArtistName: String,
    val festivalId: String,
    val festivalYear: Int,
    val eventTypeStr: String,
)

object FavoritesMigrationHelper {

    fun cleanBandName(rawName: String): String {
        return rawName.replace(Regex("\\s*\\(Signing\\)$", RegexOption.IGNORE_CASE), "").trim()
    }

    val centralRegistry: CentralIdRegistry
        get() = Legacy2026IdentitySeed.createCentralIdRegistry()

    val legacyToNewEventIdMap: Map<String, String>
        get() = Legacy2026IdentitySeed.LEGACY_TO_NEW_EVENT_ID_MAP

    val HISTORICAL_CONFLICT_IDS: Set<String> = Collections.unmodifiableSet(setOf("21", "24"))

    val HISTORICAL_CONFLICT_CANDIDATES: Map<String, List<String>> = Collections.unmodifiableMap(
        mapOf(
            "21" to Collections.unmodifiableList(listOf("evt_rhz_2026_band_dominum_live_1", "evt_rhz_2026_band_haematom_live_1")),
            "24" to Collections.unmodifiableList(listOf("evt_rhz_2026_band_haematom_live_1", "evt_rhz_2026_band_dominum_live_1")),
        )
    )

    val INTERIM_ID_MIGRATION_MAP: Map<String, String> = Collections.unmodifiableMap(
        mapOf(
            "band_t_r" to "band_tyr",
            "evt_rhz_2025_band_t_r_live_1" to "evt_rhz_2025_band_tyr_live_1",
            "evt_rhz_2026_band_t_r_live_1" to "evt_rhz_2026_band_tyr_live_1",
            "evt_rhz_2027_band_t_r_live_1" to "evt_rhz_2027_band_tyr_live_1",

            "band_handgemeng" to "band_h_ndgemeng",
            "evt_rhz_2027_band_handgemeng_live_1" to "evt_rhz_2027_band_h_ndgemeng_live_1",

            "band_setyoursails" to "band_sety_ursails",
            "evt_rhz_2027_band_setyoursails_live_1" to "evt_rhz_2027_band_sety_ursails_live_1",

            "band_skald" to "band_sk_ld",
            "evt_rhz_2027_band_skald_live_1" to "evt_rhz_2027_band_sk_ld_live_1"
        )
    )

    fun migrateInterimId(id: String): String {
        return INTERIM_ID_MIGRATION_MAP[id] ?: id
    }

    fun validateMappingEntries(entries: List<MappingValidationEntry>): List<String> {
        val issues = mutableListOf<String>()
        val legacySeen = mutableSetOf<String>()
        val newEventSeen = mutableSetOf<String>()
        val bandIdToCleanedName = mutableMapOf<String, String>()

        val reg = centralRegistry
        val regBands = reg.getAllBands().associateBy { it.bandId }
        val regEvents = reg.getAllEvents().associateBy { it.eventId }
        val seedMap = Legacy2026IdentitySeed.LEGACY_TO_NEW_EVENT_ID_MAP
        val seedEventsMap = Legacy2026IdentitySeed.EVENTS.associateBy { it.eventId }
        val seedBandsMap = Legacy2026IdentitySeed.BANDS.associateBy { it.bandId }

        for (i in entries.indices) {
            val entry = entries[i]
            val legacyId = entry.legacyEventId
            val newEventId = entry.newEventId
            val bandId = entry.bandId
            val cleanedName = entry.cleanedArtistName
            val festivalId = entry.festivalId
            val festivalYear = entry.festivalYear
            val eventTypeStr = entry.eventTypeStr

            if (legacyId.isBlank()) {
                issues.add("Leere legacyEventId an Position $i")
            } else if (!legacySeen.add(legacyId)) {
                issues.add("Doppelte legacyEventId '$legacyId' an Position $i")
            }

            if (newEventId.isBlank()) {
                issues.add("Leere newEventId an Position $i")
            } else if (!newEventSeen.add(newEventId)) {
                issues.add("Doppelte newEventId '$newEventId' an Position $i")
            }

            if (festivalId != "rhz-2026") {
                issues.add("Falsche festivalId '$festivalId' für Event '$legacyId'")
            }

            if (festivalYear != 2026) {
                issues.add("Falsches festivalYear '$festivalYear' für Event '$legacyId'")
            }

            if (eventTypeStr != "BAND" && eventTypeStr != "SIGNING") {
                issues.add("Ungültiger Veranstaltungstyp '$eventTypeStr' für Event '$legacyId'")
            }

            if (bandId.isBlank()) {
                issues.add("Leere bandId für Event '$legacyId'")
            } else {
                val existingName = bandIdToCleanedName[bandId]
                if (existingName != null && !existingName.equals(cleanedName, ignoreCase = true)) {
                    issues.add("Widersprüchlicher Künstlername für bandId '$bandId': war '$existingName', jetzt '$cleanedName'")
                } else {
                    bandIdToCleanedName[bandId] = cleanedName
                }
            }

            if (newEventId.isNotBlank() && !regEvents.containsKey(newEventId)) {
                issues.add("Event '$newEventId' nicht in CentralIdRegistry gefunden")
            } else if (newEventId.isNotBlank()) {
                val regEvt = regEvents[newEventId]
                if (regEvt != null && regEvt.bandId != bandId) {
                    issues.add("Band-Referenz im Registry für Event '$newEventId' weicht ab: Registry hat '${regEvt.bandId}', Eintrag hat '$bandId'")
                }
            }

            if (bandId.isNotBlank() && !regBands.containsKey(bandId)) {
                issues.add("Band '$bandId' nicht in CentralIdRegistry gefunden")
            }

            val expectedNewEventId = seedMap[legacyId]
            if (expectedNewEventId == null) {
                issues.add("Alt-ID '$legacyId' existiert nicht in ursprünglichen Legacy2026IdentitySeed-Veranstaltungsdaten")
            } else {
                val seedEvt = seedEventsMap[expectedNewEventId]
                val seedBand = seedEvt?.let { seedBandsMap[it.bandId] }
                val expectedCleanedName = seedBand?.canonicalName?.let { cleanBandName(it) } ?: ""
                if (cleanedName.isNotBlank() && expectedCleanedName.isNotBlank() && !cleanedName.equals(expectedCleanedName, ignoreCase = true)) {
                    issues.add("Künstlername für Alt-ID '$legacyId' weicht von Originaldaten ab: '$cleanedName' vs '$expectedCleanedName'")
                }
                if (eventTypeStr.isNotBlank() && seedEvt != null && eventTypeStr != seedEvt.type.name) {
                    issues.add("Veranstaltungstyp für Alt-ID '$legacyId' weicht von Originaldaten ab: '$eventTypeStr' vs '${seedEvt.type.name}'")
                }
                if (newEventId.isNotBlank() && newEventId != expectedNewEventId) {
                    issues.add("Abweichende oder vertauschte Ziel-Event-ID für Alt-ID '$legacyId': ist '$newEventId', erwartet wurde '$expectedNewEventId'")
                }
            }
        }

        val expectedLegacyIds = seedMap.keys
        val missingLegacyIds = expectedLegacyIds - legacySeen
        if (missingLegacyIds.isNotEmpty()) {
            issues.add("Fehlende Alt-IDs im Mapping: $missingLegacyIds")
        }

        val extraLegacyIds = legacySeen - expectedLegacyIds
        if (extraLegacyIds.isNotEmpty()) {
            issues.add("Zusätzliche Alt-IDs im Mapping: $extraLegacyIds")
        }

        return issues
    }

    fun validateActiveMapping(): List<String> {
        val reg = centralRegistry
        val regBands = reg.getAllBands().associateBy { it.bandId }
        val regEvents = reg.getAllEvents().associateBy { it.eventId }
        val seedEventsMap = Legacy2026IdentitySeed.EVENTS.associateBy { it.eventId }
        val seedBandsMap = Legacy2026IdentitySeed.BANDS.associateBy { it.bandId }

        val entries = legacyToNewEventIdMap.map { (legacyId, targetEventId) ->
            val regEvent = regEvents[targetEventId] ?: seedEventsMap[targetEventId]
            val regBand = regEvent?.let { regBands[it.bandId] ?: seedBandsMap[it.bandId] }

            MappingValidationEntry(
                legacyEventId = legacyId,
                newEventId = targetEventId,
                bandId = regEvent?.bandId ?: "",
                cleanedArtistName = regBand?.canonicalName ?: "",
                festivalId = regEvent?.festivalId ?: "rhz-2026",
                festivalYear = 2026,
                eventTypeStr = regEvent?.type?.name ?: "BAND",
            )
        }

        return validateMappingEntries(entries)
    }

    fun validateMappingJson(array: org.json.JSONArray): List<String> {
        val entries = mutableListOf<MappingValidationEntry>()
        val missingFieldIssues = mutableListOf<String>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            if (!obj.has("legacyEventId") || obj.isNull("legacyEventId")) missingFieldIssues.add("Fehlendes Pflichtfeld 'legacyEventId' in JSON-Eintrag $i")
            if (!obj.has("newEventId") || obj.isNull("newEventId")) missingFieldIssues.add("Fehlendes Pflichtfeld 'newEventId' in JSON-Eintrag $i")
            if (!obj.has("bandId") || obj.isNull("bandId")) missingFieldIssues.add("Fehlendes Pflichtfeld 'bandId' in JSON-Eintrag $i")
            if (!obj.has("cleanedArtistName") || obj.isNull("cleanedArtistName")) missingFieldIssues.add("Fehlendes Pflichtfeld 'cleanedArtistName' in JSON-Eintrag $i")
            if (!obj.has("festivalId") || obj.isNull("festivalId")) missingFieldIssues.add("Fehlendes Pflichtfeld 'festivalId' in JSON-Eintrag $i")
            if (!obj.has("festivalYear") || obj.isNull("festivalYear")) missingFieldIssues.add("Fehlendes Pflichtfeld 'festivalYear' in JSON-Eintrag $i")
            if (!obj.has("eventType") || obj.isNull("eventType")) missingFieldIssues.add("Fehlendes Pflichtfeld 'eventType' in JSON-Eintrag $i")

            entries.add(
                MappingValidationEntry(
                    legacyEventId = if (obj.has("legacyEventId") && !obj.isNull("legacyEventId")) obj.getString("legacyEventId") else "",
                    newEventId = if (obj.has("newEventId") && !obj.isNull("newEventId")) obj.getString("newEventId") else "",
                    bandId = if (obj.has("bandId") && !obj.isNull("bandId")) obj.getString("bandId") else "",
                    cleanedArtistName = if (obj.has("cleanedArtistName") && !obj.isNull("cleanedArtistName")) obj.getString("cleanedArtistName") else "",
                    festivalId = if (obj.has("festivalId") && !obj.isNull("festivalId")) obj.getString("festivalId") else "",
                    festivalYear = if (obj.has("festivalYear") && !obj.isNull("festivalYear")) obj.getInt("festivalYear") else -1,
                    eventTypeStr = if (obj.has("eventType") && !obj.isNull("eventType")) obj.getString("eventType") else "",
                )
            )
        }
        return missingFieldIssues + validateMappingEntries(entries)
    }

    fun migrateFavoritesWithMapping(
        legacyFavoriteIds: Set<String>,
        mappingEntries: List<MappingValidationEntry>,
        validNewEventIds: Set<String>? = null,
        isKnown2026Origin: Boolean = false,
    ): FavoritesMigrationResult {
        val validationIssues = validateMappingEntries(mappingEntries)
        if (validationIssues.isNotEmpty()) {
            throw IllegalStateException("Produktive Favoriten-Migration abgebrochen. Ungültiges Migrationsmapping: ${validationIssues.joinToString("; ")}")
        }
        val customMap = mappingEntries.associate { it.legacyEventId to it.newEventId }
        val canonicalEvents = customMap.values.toSet()
        val effectiveValidSet = validNewEventIds ?: canonicalEvents

        val migrated = mutableSetOf<String>()
        val unknown = mutableListOf<String>()
        val conflicts = mutableListOf<String>()
        val conflictCandidatesMap = mutableMapOf<String, List<String>>()

        for (rawId in legacyFavoriteIds) {
            val legacyId = migrateInterimId(rawId)
            if (!isKnown2026Origin && HISTORICAL_CONFLICT_IDS.contains(legacyId)) {
                conflicts.add(legacyId)
                HISTORICAL_CONFLICT_CANDIDATES[legacyId]?.let { candidates ->
                    conflictCandidatesMap[legacyId] = candidates
                }
                continue
            }

            val mappedNewId = customMap[legacyId]
            if (mappedNewId != null) {
                if (effectiveValidSet.contains(mappedNewId)) {
                    migrated.add(mappedNewId)
                } else {
                    unknown.add(legacyId)
                }
            } else if (effectiveValidSet.contains(legacyId)) {
                migrated.add(legacyId)
            } else {
                unknown.add(legacyId)
            }
        }

        return FavoritesMigrationResult(
            migratedFavoriteIds = migrated,
            unknownIds = unknown,
            conflictingIds = conflicts,
            conflictCandidates = conflictCandidatesMap,
        )
    }

    fun migrateFavorites(
        legacyFavoriteIds: Set<String>,
        validNewEventIds: Set<String>? = null,
        isKnown2026Origin: Boolean = true,
    ): FavoritesMigrationResult {
        val activeIssues = validateActiveMapping()
        if (activeIssues.isNotEmpty()) {
            throw IllegalStateException("Produktive Favoriten-Migration abgebrochen. Ungültiges Migrationsmapping: ${activeIssues.joinToString("; ")}")
        }

        val canonical2026Events = legacyToNewEventIdMap.values.toSet()

        val effectiveValidSet = if (validNewEventIds != null) {
            validNewEventIds.filter { it.startsWith("evt_rhz_2026_") }.toSet()
        } else {
            canonical2026Events
        }

        val migrated = mutableSetOf<String>()
        val unknown = mutableListOf<String>()
        val conflicts = mutableListOf<String>()
        val conflictCandidatesMap = mutableMapOf<String, List<String>>()

        for (rawId in legacyFavoriteIds) {
            val legacyId = migrateInterimId(rawId)
            if (!isKnown2026Origin && HISTORICAL_CONFLICT_IDS.contains(legacyId)) {
                conflicts.add(legacyId)
                HISTORICAL_CONFLICT_CANDIDATES[legacyId]?.let { candidates ->
                    conflictCandidatesMap[legacyId] = candidates
                }
                continue
            }

            val mappedNewId = legacyToNewEventIdMap[legacyId]
            if (mappedNewId != null) {
                if (effectiveValidSet.contains(mappedNewId)) {
                    migrated.add(mappedNewId)
                } else {
                    unknown.add(legacyId)
                }
            } else if (effectiveValidSet.contains(legacyId)) {
                migrated.add(legacyId)
            } else {
                unknown.add(legacyId)
            }
        }

        return FavoritesMigrationResult(
            migratedFavoriteIds = migrated,
            unknownIds = unknown,
            conflictingIds = conflicts,
            conflictCandidates = conflictCandidatesMap,
        )
    }

    fun migrateLegacyUserFavorites(
        legacyFavoriteIds: Set<String>,
        validNewEventIds: Set<String>? = null,
    ): FavoritesMigrationResult = migrateFavorites(
        legacyFavoriteIds = legacyFavoriteIds,
        validNewEventIds = validNewEventIds,
        isKnown2026Origin = false,
    )
}

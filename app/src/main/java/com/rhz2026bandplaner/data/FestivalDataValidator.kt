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
    val conflictCandidates: Map<String, List<String>> = emptyMap(),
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

    /**
     * Zentrales ID-Register für 2026er Künstler- und Event-Identitäten.
     * Nutzt den festen Ausgangsbestand aus [Legacy2026IdentitySeed].
     */
    val centralRegistry: CentralIdRegistry by lazy {
        Legacy2026IdentitySeed.createCentralIdRegistry()
    }

    /**
     * Vollständiges kanonisches Mapping aller 96 tatsächlichen 2026er Alt-Events aus `rockharz2026Bands`.
     * 56 Konzerte ("1".."56") + 40 Autogrammstunden ("sig_1".."sig_40").
     */
    val legacyToNewEventIdMap: Map<String, String> by lazy {
        Legacy2026IdentitySeed.LEGACY_TO_NEW_EVENT_ID_MAP
    }

    /**
     * Historisch nachgewiesene Konflikt-IDs aus früheren Versionen (21 und 24).
     */
    val HISTORICAL_CONFLICT_IDS: Set<String> = setOf("21", "24")

    val HISTORICAL_CONFLICT_CANDIDATES: Map<String, List<String>> = mapOf(
        "21" to listOf("evt_rhz_2026_band_dominum_live_1", "evt_rhz_2026_band_haematom_live_1"),
        "24" to listOf("evt_rhz_2026_band_haematom_live_1", "evt_rhz_2026_band_dominum_live_1"),
    )

    /**
     * Fachlich einheitliche Validierungslogik für eine Liste von Mapping-Einträgen.
     * Validiert die Einträge VOR ihrer Umwandlung in eine Map, damit doppelte Schlüssel nicht verschluckt werden.
     */
    fun validateMappingEntries(entries: List<MappingValidationEntry>): List<String> {
        val issues = mutableListOf<String>()
        val legacySeen = mutableSetOf<String>()
        val newEventSeen = mutableSetOf<String>()
        val bandIdToCleanedName = mutableMapOf<String, String>()

        val reg = centralRegistry
        val regBands = reg.getAllBands().associateBy { it.bandId }
        val regEvents = reg.getAllEvents().associateBy { it.eventId }
        val originalBandsMap = rockharz2026Bands.associateBy { it.id }
        val seedMap = Legacy2026IdentitySeed.LEGACY_TO_NEW_EVENT_ID_MAP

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

            val origBand = originalBandsMap[legacyId]
            if (origBand == null) {
                issues.add("Alt-ID '$legacyId' existiert nicht in ursprünglichen rockharz2026Bands-Veranstaltungsdaten")
            } else {
                val expectedCleanedName = cleanBandName(origBand.name)
                if (cleanedName.isNotBlank() && !cleanedName.equals(expectedCleanedName, ignoreCase = true)) {
                    issues.add("Künstlername für Alt-ID '$legacyId' weicht von Originaldaten ab: '$cleanedName' vs '$expectedCleanedName'")
                }
                if (eventTypeStr.isNotBlank() && eventTypeStr != origBand.type.name) {
                    issues.add("Veranstaltungstyp für Alt-ID '$legacyId' weicht von Originaldaten ab: '$eventTypeStr' vs '${origBand.type.name}'")
                }
                val expectedNewEventId = seedMap[legacyId]
                if (newEventId.isNotBlank() && newEventId != expectedNewEventId) {
                    issues.add("Abweichende oder vertauschte Ziel-Event-ID für Alt-ID '$legacyId': ist '$newEventId', erwartet wurde '$expectedNewEventId'")
                }
            }
        }

        val expectedLegacyIds = originalBandsMap.keys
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

    /**
     * Führt eine strukturierte Validierung des aktiven Migrationsmappings durch.
     */
    fun validateActiveMapping(): List<String> {
        val originalBandsMap = rockharz2026Bands.associateBy { it.id }
        val reg = centralRegistry
        val regBands = reg.getAllBands().associateBy { it.bandId }
        val regEvents = reg.getAllEvents().associateBy { it.eventId }

        val entries = legacyToNewEventIdMap.map { (legacyId, targetEventId) ->
            val origBand = originalBandsMap[legacyId]
            val regEvent = regEvents[targetEventId]
            val regBand = regEvent?.let { regBands[it.bandId] }

            MappingValidationEntry(
                legacyEventId = legacyId,
                newEventId = targetEventId,
                bandId = regEvent?.bandId ?: origBand?.let { StableIdGenerator.generateBandId(cleanBandName(it.name)) } ?: "",
                cleanedArtistName = regBand?.canonicalName ?: origBand?.let { cleanBandName(it.name) } ?: "",
                festivalId = regEvent?.festivalId ?: "rhz-2026",
                festivalYear = 2026,
                eventTypeStr = regEvent?.type?.name ?: origBand?.type?.name ?: "BAND",
            )
        }

        return validateMappingEntries(entries)
    }

    /**
     * Validiert ein übergebenes Mapping-JSON-Array auf Vollständigkeit, Konsistenz und Korrektheit.
     * Nutzt dieselbe fachliche Validierungslogik vor Map-Konvertierung.
     */
    fun validateMappingJson(array: org.json.JSONArray): List<String> {
        val entries = mutableListOf<MappingValidationEntry>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            entries.add(
                MappingValidationEntry(
                    legacyEventId = obj.optString("legacyEventId"),
                    newEventId = obj.optString("newEventId"),
                    bandId = obj.optString("bandId"),
                    cleanedArtistName = obj.optString("cleanedArtistName"),
                    festivalId = obj.optString("festivalId", "rhz-2026"),
                    festivalYear = obj.optInt("festivalYear", 2026),
                    eventTypeStr = obj.optString("eventType", "BAND"),
                )
            )
        }
        return validateMappingEntries(entries)
    }

    /**
     * Verbindliche produktive Migrationsausführung mit vorgeschalteter Validierung.
     * Bricht bei einem ungültigen Mapping strikt ab.
     */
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

        for (legacyId in legacyFavoriteIds) {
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

    /**
     * Sichere Migrationsfunktion für tatsächliche Nutzerfavoriten bei unklarer Herkunft.
     * Setzt KEINE bekannte Herkunft voraus.
     */
    fun migrateLegacyUserFavorites(
        legacyFavoriteIds: Set<String>,
        validNewEventIds: Set<String>? = null,
    ): FavoritesMigrationResult = migrateFavorites(
        legacyFavoriteIds = legacyFavoriteIds,
        validNewEventIds = validNewEventIds,
        isKnown2026Origin = false,
    )
}

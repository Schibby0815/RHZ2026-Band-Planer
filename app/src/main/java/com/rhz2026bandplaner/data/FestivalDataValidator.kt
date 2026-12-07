package com.rhz2026bandplaner.data

import java.util.zip.CRC32

sealed class ValidationResult {
    data class Success(val warnings: List<String> = emptyList()) : ValidationResult()
    data class Error(val errors: List<String>, val warnings: List<String> = emptyList()) : ValidationResult()
}

object FestivalDataValidator {
    fun validate(
        yearData: FestivalYearData,
        bands: List<Band>,
        events: List<FestivalEvent>,
    ): ValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        // 1. Eindeutige Band-IDs
        val bandIdCounts = bands.groupingBy { it.bandId }.eachCount()
        bandIdCounts.filter { it.value > 1 }.forEach { (id, count) ->
            errors.add("Doppelte Band-ID gefunden: '$id' ($count Mal vorhanden)")
        }

        // 2. Eindeutige Event-IDs
        val eventIdCounts = events.groupingBy { it.eventId }.eachCount()
        eventIdCounts.filter { it.value > 1 }.forEach { (id, count) ->
            errors.add("Doppelte Event-ID gefunden: '$id' ($count Mal vorhanden)")
        }

        // 3. Gleichnamige Bands ohne Disambiguierung
        val bandNameCounts = bands.groupingBy { it.name.lowercase().trim() }.eachCount()
        bandNameCounts.filter { it.value > 1 }.forEach { (name, count) ->
            warnings.add("Gleichnamige Bands gefunden: '$name' ($count Bands haben denselben Namen)")
        }

        val validBandIds = bands.map { it.bandId }.toSet()
        val validEventIds = events.map { it.eventId }.toSet()

        // 4. Band-Referenzen in Events prüfen
        for (event in events) {
            if (!validBandIds.contains(event.bandId)) {
                errors.add("Event '${event.eventId}' referenziert eine nicht existierende Band-ID: '${event.bandId}'")
            }

            // 5. Start- und Endzeitpunkte prüfen
            if (event.startTime != null && event.endTime != null) {
                if (!event.endTime.isAfter(event.startTime)) {
                    errors.add("Event '${event.eventId}': Endzeit (${event.endTime}) muss nach der Startzeit (${event.startTime}) liegen")
                }
            }

            // 6. Ersatz-Event Referenz prüfen
            if (event.replacedEventId != null && !validEventIds.contains(event.replacedEventId)) {
                errors.add("Event '${event.eventId}' referenziert ein nicht existierendes Ersatz-Event: '${event.replacedEventId}'")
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
     * Kollisionssicherer 31-Bit Integer Hash Code für PendingIntent-Request-Codes & Notifications
     * unter Verwendung von CRC32.
     */
    fun generateNotificationId(eventId: String): Int {
        val crc = CRC32()
        crc.update(eventId.toByteArray(Charsets.UTF_8))
        return (crc.value and 0x7FFFFFFF).toInt()
    }
}

object FavoritesMigrationHelper {

    /**
     * Zuordnungsmatrix von 2026er Alt-IDs ("1".."56", "sig_1".."sig_40") zu neuen stabilen Event-IDs.
     */
    val legacyToNewEventIdMap: Map<String, String> by lazy {
        val map = mutableMapOf<String, String>()
        for (band in rockharz2026Bands) {
            val bandId = StableIdGenerator.generateBandId(band.name)
            val newEventId = StableIdGenerator.generateEventId("rhz-2026", bandId, band.type, 1)
            map[band.id] = newEventId
        }
        map
    }

    fun migrateFavorites(legacyFavoriteIds: Set<String>): Set<String> {
        val migrated = mutableSetOf<String>()
        val unknownIds = mutableListOf<String>()

        for (legacyId in legacyFavoriteIds) {
            val newId = legacyToNewEventIdMap[legacyId]
            if (newId != null) {
                migrated.add(newId)
            } else if (legacyId.startsWith("evt_")) {
                // Bereits neu migrierte ID
                migrated.add(legacyId)
            } else {
                unknownIds.add(legacyId)
            }
        }
        return migrated
    }
}

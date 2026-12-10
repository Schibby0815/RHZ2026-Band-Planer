package com.rhz2026bandplaner.generator

import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.Legacy2026IdentitySeed
import com.rhz2026bandplaner.data.RegisteredBandIdentity
import com.rhz2026bandplaner.data.RegisteredEventIdentity
import com.rhz2026bandplaner.data.ThemePreset
import com.rhz2026bandplaner.data.rockharz2026Bands
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalTime

/**
 * Reproduzierbare Generierungsroutine für den produktiven JSON-Datenbestand.
 * Befindet sich ausschließlich im Test-Quellcode (außerhalb des App-Laufzeitcodes).
 */
object FestivalDataPackageGenerator {

    data class GeneratedPackage(
        val files: Map<String, ByteArray>,
        val checksums: Map<String, String>,
    )

    fun generatePackageFiles(): GeneratedPackage {
        val registry = Legacy2026IdentitySeed.createCentralIdRegistry()
        val seedMap = Legacy2026IdentitySeed.LEGACY_TO_NEW_EVENT_ID_MAP
        val origBandsMap = rockharz2026Bands.associateBy { it.id }

        val regEventsMap: Map<String, RegisteredEventIdentity> = registry.getAllEvents().associateBy { it.eventId }
        val regBandsMap: Map<String, RegisteredBandIdentity> = registry.getAllBands().associateBy { it.bandId }

        // Mappe Registry-Bands strikt über Event-ID-Beziehungen zu rockharz2026Bands
        val bandsArray = JSONArray()
        for (b in registry.getAllBands()) {
            val assignedEventIds = registry.getAllEvents().filter { it.bandId == b.bandId }.map { it.eventId }

            val origBandIds = seedMap.entries
                .filter { it.value in assignedEventIds }
                .map { it.key }

            val origBands = origBandIds.mapNotNull { origBandsMap[it] }
            val concertOrigBand = origBands.find { it.type == com.rhz2026bandplaner.data.EventType.BAND } ?: origBands.firstOrNull()

            val bObj = JSONObject()
            bObj.put("bandId", b.bandId)
            bObj.put("name", b.canonicalName)

            val countryEmoji = concertOrigBand?.countryEmoji?.takeIf { it.isNotBlank() }
            val isoCode = b.countryCode ?: emojiToIsoCountryCode(countryEmoji)
            if (isoCode != null) {
                bObj.put("countryCode", isoCode)
            }

            if (b.musicBrainzId != null) bObj.put("musicBrainzId", b.musicBrainzId)
            if (b.spotifyId != null) bObj.put("spotifyId", b.spotifyId)
            if (b.wikidataId != null) bObj.put("wikidataId", b.wikidataId)
            bObj.put("alternativeNames", JSONArray(b.knownAliases))

            val countryName = concertOrigBand?.countryName?.takeIf { it.isNotBlank() }
            if (countryName != null) bObj.put("country", countryName)

            val genre = concertOrigBand?.genre?.takeIf { it.isNotBlank() }
            if (genre != null) bObj.put("genre", genre)

            val foundedYearStr = concertOrigBand?.foundedYear?.takeIf { it.isNotBlank() }
            if (foundedYearStr != null) {
                val yearInt = foundedYearStr.toIntOrNull()
                    ?: throw IllegalStateException("Ungültiges Gründungsjahr '$foundedYearStr' für Band '${b.bandId}'.")
                bObj.put("foundedYear", yearInt)
            }

            bObj.put("subgenres", JSONArray())
            bObj.put("images", JSONArray())
            bObj.put("sources", JSONArray())
            bandsArray.put(bObj)
        }
        val bandsJson = bandsArray.toString(2)

        val eventsArray = JSONArray()
        for (orig in rockharz2026Bands) {
            val newEventId = seedMap[orig.id]
                ?: throw IllegalStateException("Keine Zuordnung für Original-Event '${orig.id}' in LEGACY_TO_NEW_EVENT_ID_MAP")
            val regEvent = regEventsMap[newEventId]
                ?: throw IllegalStateException("Referenziertes Registry-Event '$newEventId' nicht gefunden.")
            val regBand = regBandsMap[regEvent.bandId]
                ?: throw IllegalStateException("Referenzierte Registry-Band '${regEvent.bandId}' nicht gefunden.")

            val start = orig.startTime!!
            val end = orig.endTime!!

            val festivalDate = if (start.toLocalTime().isBefore(LocalTime.of(6, 0))) {
                start.toLocalDate().minusDays(1).toString()
            } else {
                start.toLocalDate().toString()
            }

            val eObj = JSONObject()
            eObj.put("eventId", regEvent.eventId)
            eObj.put("bandId", regBand.bandId)
            eObj.put("festivalId", regEvent.festivalId)
            eObj.put("type", orig.type.name)
            eObj.put("status", "SCHEDULED")
            eObj.put("dayDate", festivalDate)
            eObj.put("startTime", start.toString())
            eObj.put("endTime", end.toString())
            eObj.put("stage", orig.stage)
            eObj.put("sources", JSONArray())
            eventsArray.put(eObj)
        }

        val yearObj = JSONObject()
        yearObj.put("festivalId", "rhz-2026")
        yearObj.put("year", 2026)
        yearObj.put("name", "ROCKHARZ 2026")
        yearObj.put("startDate", "2026-07-01")
        yearObj.put("endDate", "2026-07-04")
        yearObj.put("timeZone", "Europe/Berlin")
        yearObj.put("programStatus", "FULL_RUNNING_ORDER")
        yearObj.put("bandIds", JSONArray(registry.getAllBands().map { it.bandId }))
        yearObj.put("eventIds", JSONArray(registry.getAllEvents().map { it.eventId }))
        yearObj.put("themePresetId", "theme_rockharz_2026")
        yearObj.put("dataVersion", 1)
        yearObj.put("sources", JSONArray())
        yearObj.put("events", eventsArray)

        val festival2026Json = yearObj.toString(2)
        val festival2026Bytes = festival2026Json.toByteArray(Charsets.UTF_8)
        val festival2026Sha = FestivalDataPackageValidator.computeSha256(festival2026Bytes)

        val manifestObj = JSONObject()
        manifestObj.put("schemaVersion", 1)
        manifestObj.put("latestYear", 2026)

        val yearsArr = JSONArray()
        val yEntry = JSONObject()
        yEntry.put("festivalId", "rhz-2026")
        yEntry.put("year", 2026)
        yEntry.put("dataVersion", 1)
        yEntry.put("dataUrl", "json/festival_2026.json")
        yEntry.put("checksumSha256", festival2026Sha)
        yearsArr.put(yEntry)

        manifestObj.put("years", yearsArr)
        val manifestJson = manifestObj.toString(2)

        // Übernehme das geprüfte ThemePreset.DEFAULT_ROCKHARZ mit unterschiedlichen Hell/Dunkel-Farben
        val defaultPreset = ThemePreset.DEFAULT_ROCKHARZ
        val themesArr = JSONArray()
        val themeObj = JSONObject()
        themeObj.put("themeId", "theme_rockharz_2026")
        themeObj.put("name", "ROCKHARZ 2026 Theme")
        themeObj.put("festivalYearRef", 2026)
        themeObj.put("lightColors", JSONObject().apply {
            put("background", defaultPreset.lightColors.background)
            put("surface", defaultPreset.lightColors.surface)
            put("primaryText", defaultPreset.lightColors.primaryText)
            put("secondaryText", defaultPreset.lightColors.secondaryText)
            put("accent", defaultPreset.lightColors.accent)
            put("warning", defaultPreset.lightColors.warning)
            put("error", defaultPreset.lightColors.error)
        })
        themeObj.put("darkColors", JSONObject().apply {
            put("background", defaultPreset.darkColors.background)
            put("surface", defaultPreset.darkColors.surface)
            put("primaryText", defaultPreset.darkColors.primaryText)
            put("secondaryText", defaultPreset.darkColors.secondaryText)
            put("accent", defaultPreset.darkColors.accent)
            put("warning", defaultPreset.darkColors.warning)
            put("error", defaultPreset.darkColors.error)
        })
        themesArr.put(themeObj)
        val themesJson = themesArr.toString(2)

        // Initiales Changelog ist ein leeres Array (keine erfundenen Einträge)
        val changelogArr = JSONArray()
        val changelogJson = changelogArr.toString(2)

        val registryJson = registry.toJsonString()

        val filesMap = mapOf(
            "manifest.json" to manifestJson.toByteArray(Charsets.UTF_8),
            "bands.json" to bandsJson.toByteArray(Charsets.UTF_8),
            "themes.json" to themesJson.toByteArray(Charsets.UTF_8),
            "id_registry.json" to registryJson.toByteArray(Charsets.UTF_8),
            "changelog.json" to changelogJson.toByteArray(Charsets.UTF_8),
            "json/festival_2026.json" to festival2026Bytes
        )

        val checksumsMap = filesMap.mapValues { FestivalDataPackageValidator.computeSha256(it.value) }

        return GeneratedPackage(files = filesMap, checksums = checksumsMap)
    }

    fun writePackageToAssetsDir(assetsDir: File) {
        val pkg = generatePackageFiles()
        for ((relPath, bytes) in pkg.files) {
            val file = File(assetsDir, relPath)
            file.parentFile?.mkdirs()
            file.writeBytes(bytes)
        }
    }

    private fun emojiToIsoCountryCode(emoji: String?): String? {
        if (emoji.isNullOrBlank()) return null
        return when (emoji) {
            "🇩🇪" -> "DE"
            "🇦🇹" -> "AT"
            "🇸🇪" -> "SE"
            "🇫🇮" -> "FI"
            "🇬🇧" -> "GB"
            "🇺🇸" -> "US"
            "🇮🇹" -> "IT"
            "🇵🇱" -> "PL"
            "🇳🇴" -> "NO"
            "🇦🇺" -> "AU"
            "🇨🇭" -> "CH"
            "🇯🇵" -> "JP"
            "🇨🇦" -> "CA"
            "🇧🇷" -> "BR"
            "🇩🇰" -> "DK"
            else -> {
                if (emoji.matches(Regex("^[A-Z]{2}$"))) {
                    emoji
                } else {
                    throw IllegalStateException("Nicht auflösbare Länderflagge/Emoji gefunden: '$emoji'")
                }
            }
        }
    }
}

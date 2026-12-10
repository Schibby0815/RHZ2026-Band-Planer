package com.rhz2026bandplaner.generator

import com.rhz2026bandplaner.data.CentralIdRegistry
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.Legacy2026IdentitySeed
import com.rhz2026bandplaner.data.RegisteredBandIdentity
import com.rhz2026bandplaner.data.RegisteredEventIdentity
import com.rhz2026bandplaner.data.StableIdGenerator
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

        // 1. Definiere die 50 offiziell bestätigten Bands für ROCKHARZ 2027
        val raw2027Events = listOf(
            // Mittwoch, 07.07.2027 (9 Bands)
            "2027-07-07" to "Angelus Apatrida",
            "2027-07-07" to "Arch Enemy",
            "2027-07-07" to "Dropkick Murphys",
            "2027-07-07" to "Dust Bolt",
            "2027-07-07" to "Gutalax",
            "2027-07-07" to "Motörizer",
            "2027-07-07" to "Orbit Culture",
            "2027-07-07" to "Orden Ogan",
            "2027-07-07" to "Our Promise",

            // Donnerstag, 08.07.2027 (12 Bands)
            "2027-07-08" to "Beast In Black",
            "2027-07-08" to "Bruce Dickinson",
            "2027-07-08" to "Burning Witches",
            "2027-07-08" to "Eisbrecher",
            "2027-07-08" to "Equilibrium",
            "2027-07-08" to "H-Blockx",
            "2027-07-08" to "Håndgemeng",
            "2027-07-08" to "Metal Church",
            "2027-07-08" to "Schattenmann",
            "2027-07-08" to "Skáld",
            "2027-07-08" to "Third Class Party",
            "2027-07-08" to "Turbobier",

            // Freitag, 09.07.2027 (14 Bands)
            "2027-07-09" to "Accept",
            "2027-07-09" to "Alestorm",
            "2027-07-09" to "All For Metal",
            "2027-07-09" to "Elvenking",
            "2027-07-09" to "Emil Bulls",
            "2027-07-09" to "Grave Digger",
            "2027-07-09" to "Jayler",
            "2027-07-09" to "Katerfahrt",
            "2027-07-09" to "Korpiklaani",
            "2027-07-09" to "Lord Of The Lost",
            "2027-07-09" to "Mixed Up Everything",
            "2027-07-09" to "Nestor",
            "2027-07-09" to "Storm Seeker",
            "2027-07-09" to "The Sisters Of Mercy",

            // Samstag, 10.07.2027 (15 Bands)
            "2027-07-10" to "Amon Amarth",
            "2027-07-10" to "Coppelius",
            "2027-07-10" to "Dartagnan",
            "2027-07-10" to "Eluveitie",
            "2027-07-10" to "Fear Factory",
            "2027-07-10" to "Gwar",
            "2027-07-10" to "Igel vs. Shark",
            "2027-07-10" to "Jinjer",
            "2027-07-10" to "Marduk",
            "2027-07-10" to "Myrath",
            "2027-07-10" to "Neaera",
            "2027-07-10" to "Setyøursails",
            "2027-07-10" to "Tankard",
            "2027-07-10" to "Vanaheim",
            "2027-07-10" to "Vulvarine"
        )

        check(raw2027Events.size == 50) { "Exakt 50 Bestätigungen für 2027 erwartet, aber ${raw2027Events.size} gefunden." }

        // Registriere 2027-Bands und -Events unter Erhaltung wiederkehrender Künstleridentitäten
        val existingBandsByCanonical = registry.getAllBands().associateBy { it.canonicalName.lowercase() }.toMutableMap()

        val events2027Array = JSONArray()
        val bandIds2027 = mutableListOf<String>()
        val eventIds2027 = mutableListOf<String>()

        for ((dayDate, bandName) in raw2027Events) {
            val existingBand = existingBandsByCanonical[bandName.lowercase()]
            val bandId = if (existingBand != null) {
                existingBand.bandId
            } else {
                val newId = StableIdGenerator.generateBandId(bandName)
                val newRegBand = RegisteredBandIdentity(
                    bandId = newId,
                    canonicalName = bandName,
                    internalSourceKey = "src_rhz_2027_$newId",
                    knownAliases = listOf(bandName),
                    requiresManualReview = false
                )
                existingBandsByCanonical[bandName.lowercase()] = newRegBand
                newId
            }

            if (!bandIds2027.contains(bandId)) {
                bandIds2027.add(bandId)
            }

            val eventId = StableIdGenerator.generateEventId("rhz-2027", bandId, EventType.BAND, 1)
            eventIds2027.add(eventId)

            val eObj = JSONObject()
            eObj.put("eventId", eventId)
            eObj.put("bandId", bandId)
            eObj.put("festivalId", "rhz-2027")
            eObj.put("type", "BAND")
            eObj.put("status", "ANNOUNCED")
            eObj.put("dayDate", dayDate)
            eObj.put("startTime", JSONObject.NULL)
            eObj.put("endTime", JSONObject.NULL)
            eObj.put("stage", JSONObject.NULL)
            eObj.put("sources", JSONArray().apply {
                put(JSONObject().apply {
                    put("sourceId", "src_rhz_2027_daily_split")
                    put("sourceName", "ROCKHARZ Festival - Tagesaufteilung 2027")
                    put("url", "https://www.rockharz-festival.com/tagesaufteilung-und-tagestickets-fuer-das-rockharz-2027")
                    put("fetchedAt", "2026-11-19T00:00:00Z")
                })
            })
            events2027Array.put(eObj)
        }

        // 2. Registratur neu aufbauen mit allen 2026- und 2027-Identitäten
        val regEvents2026Map: Map<String, RegisteredEventIdentity> = registry.getAllEvents().associateBy { it.eventId }
        val regBandsMap: Map<String, RegisteredBandIdentity> = existingBandsByCanonical.values.associateBy { it.bandId }

        val regEventsAllMap = regEvents2026Map.toMutableMap()
        for ((idx, spec) in raw2027Events.withIndex()) {
            val bandName = spec.second
            val bandId = existingBandsByCanonical[bandName.lowercase()]!!.bandId
            val eventId = eventIds2027[idx]
            regEventsAllMap[eventId] = RegisteredEventIdentity(
                eventId = eventId,
                festivalId = "rhz-2027",
                bandId = bandId,
                type = EventType.BAND,
                slotIndex = 1
            )
        }

        val updatedRegistry = CentralIdRegistry(
            version = 1,
            initialBands = regBandsMap.values.toList(),
            initialEvents = regEventsAllMap.values.toList()
        )

        // 3. Erstelle 'bands.json'
        val bandsArray = JSONArray()
        for (b in updatedRegistry.getAllBands()) {
            val assignedEventIds = updatedRegistry.getAllEvents().filter { it.bandId == b.bandId }.map { it.eventId }

            val origBandIds = seedMap.entries
                .filter { it.value in assignedEventIds }
                .map { it.key }

            val origBands = origBandIds.mapNotNull { origBandsMap[it] }
            val concertOrigBand = origBands.find { it.type == EventType.BAND } ?: origBands.firstOrNull()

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

        // 4. Erstelle 2026-Events (Archivjahr)
        val events2026Array = JSONArray()
        for (orig in rockharz2026Bands) {
            val newEventId = seedMap[orig.id]
                ?: throw IllegalStateException("Keine Zuordnung für Original-Event '${orig.id}' in LEGACY_TO_NEW_EVENT_ID_MAP")
            val regEvent = regEventsAllMap[newEventId]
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
            events2026Array.put(eObj)
        }

        val year2026Obj = JSONObject()
        year2026Obj.put("festivalId", "rhz-2026")
        year2026Obj.put("year", 2026)
        year2026Obj.put("name", "ROCKHARZ 2026")
        year2026Obj.put("startDate", "2026-07-01")
        year2026Obj.put("endDate", "2026-07-04")
        year2026Obj.put("timeZone", "Europe/Berlin")
        year2026Obj.put("programStatus", "ARCHIVED")
        year2026Obj.put("bandIds", JSONArray(registry.getAllBands().map { it.bandId }))
        year2026Obj.put("eventIds", JSONArray(registry.getAllEvents().map { it.eventId }))
        year2026Obj.put("themePresetId", "theme_rockharz_2026")
        year2026Obj.put("dataVersion", 1)
        year2026Obj.put("sources", JSONArray())
        year2026Obj.put("events", events2026Array)

        val festival2026Json = year2026Obj.toString(2)
        val festival2026Bytes = festival2026Json.toByteArray(Charsets.UTF_8)
        val festival2026Sha = FestivalDataPackageValidator.computeSha256(festival2026Bytes)

        val officialSources2027 = JSONArray().apply {
            put(JSONObject().apply {
                put("sourceId", "src_rhz_2027_official_bands")
                put("sourceName", "ROCKHARZ Festival - Offizielle Bands 2027")
                put("url", "https://www.rockharz-festival.com/bands")
                put("fetchedAt", "2026-11-19T00:00:00Z")
            })
            put(JSONObject().apply {
                put("sourceId", "src_rhz_2027_daily_split")
                put("sourceName", "ROCKHARZ Festival - Tagesaufteilung 2027")
                put("url", "https://www.rockharz-festival.com/tagesaufteilung-und-tagestickets-fuer-das-rockharz-2027")
                put("fetchedAt", "2026-11-19T00:00:00Z")
            })
            put(JSONObject().apply {
                put("sourceId", "src_rhz_2027_festival_abc")
                put("sourceName", "ROCKHARZ Festival - Infos ABC")
                put("url", "https://www.rockharz-festival.com/infos/festival-abc")
                put("fetchedAt", "2026-11-19T00:00:00Z")
            })
        }

        // 5. Erstelle 2027-Jahresdatei
        val year2027Obj = JSONObject()
        year2027Obj.put("festivalId", "rhz-2027")
        year2027Obj.put("year", 2027)
        year2027Obj.put("name", "ROCKHARZ 2027")
        year2027Obj.put("startDate", "2027-07-07")
        year2027Obj.put("endDate", "2027-07-10")
        year2027Obj.put("timeZone", "Europe/Berlin")
        year2027Obj.put("programStatus", "PARTIALLY_SCHEDULED")
        year2027Obj.put("bandIds", JSONArray(bandIds2027))
        year2027Obj.put("eventIds", JSONArray(eventIds2027))
        year2027Obj.put("themePresetId", JSONObject.NULL)
        year2027Obj.put("dataVersion", 1)
        year2027Obj.put("publishedAt", "2026-11-19T00:00:00Z")
        year2027Obj.put("sources", officialSources2027)
        year2027Obj.put("events", events2027Array)

        val festival2027Json = year2027Obj.toString(2)
        val festival2027Bytes = festival2027Json.toByteArray(Charsets.UTF_8)
        val festival2027Sha = FestivalDataPackageValidator.computeSha256(festival2027Bytes)

        // 6. Erstelle Manifest
        val manifestObj = JSONObject()
        manifestObj.put("schemaVersion", 1)
        manifestObj.put("latestYear", 2027)

        val yearsArr = JSONArray()
        yearsArr.put(JSONObject().apply {
            put("festivalId", "rhz-2027")
            put("year", 2027)
            put("dataVersion", 1)
            put("dataUrl", "json/festival_2027.json")
            put("checksumSha256", festival2027Sha)
        })
        yearsArr.put(JSONObject().apply {
            put("festivalId", "rhz-2026")
            put("year", 2026)
            put("dataVersion", 1)
            put("dataUrl", "json/festival_2026.json")
            put("checksumSha256", festival2026Sha)
        })

        manifestObj.put("years", yearsArr)
        val manifestJson = manifestObj.toString(2)

        // 7. Themes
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

        // 8. Changelog
        val changelogArr = JSONArray()
        val changelogJson = changelogArr.toString(2)

        val registryJson = updatedRegistry.toJsonString()

        val filesMap = mapOf(
            "manifest.json" to manifestJson.toByteArray(Charsets.UTF_8),
            "bands.json" to bandsJson.toByteArray(Charsets.UTF_8),
            "themes.json" to themesJson.toByteArray(Charsets.UTF_8),
            "id_registry.json" to registryJson.toByteArray(Charsets.UTF_8),
            "changelog.json" to changelogJson.toByteArray(Charsets.UTF_8),
            "json/festival_2026.json" to festival2026Bytes,
            "json/festival_2027.json" to festival2027Bytes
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

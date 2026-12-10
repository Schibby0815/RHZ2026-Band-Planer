package com.rhz2026bandplaner.generator

import com.rhz2026bandplaner.data.CentralIdRegistry
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.FestivalThemeCatalog
import com.rhz2026bandplaner.data.PackageValidationResult
import com.rhz2026bandplaner.data.RegisteredBandIdentity
import com.rhz2026bandplaner.data.RegisteredEventIdentity
import com.rhz2026bandplaner.data.StableIdGenerator
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArchiveTestAssetGenerator {

    data class EventSpec(
        val dayDate: String,
        val startStr: String,
        val endStr: String?,
        val stageCode: String,
        val bandName: String,
        val type: EventType
    )

    @Test
    fun generateArchiveTestAssets() {
        val isExplicitlyAllowed = System.getProperty("rhz.enable.asset.generation") == "true"
        val triggerFile = listOf(
            File("src/test/resources/trigger_archive_asset_generation.txt"),
            File("app/src/test/resources/trigger_archive_asset_generation.txt"),
            File("trigger_archive_asset_generation.txt"),
            File("app/trigger_archive_asset_generation.txt"),
            File("../trigger_archive_asset_generation.txt"),
            File("build/tmp/trigger_archive_asset_generation.txt"),
            File("../build/tmp/trigger_archive_asset_generation.txt"),
            File("app/build/tmp/trigger_archive_asset_generation.txt"),
            File("../app/build/tmp/trigger_archive_asset_generation.txt")
        ).find { it.exists() }

        if (!isExplicitlyAllowed && triggerFile == null) {
            println("Skipping archive test asset generation because neither system property 'rhz.enable.asset.generation=true' nor trigger file is present.")
            return
        }

        if (isExplicitlyAllowed && triggerFile == null) {
            throw IllegalStateException("Archiv-Asset-Generierung wurde per System-Property '-Drhz.enable.asset.generation=true' angefordert, aber die Triggerdatei 'trigger_archive_asset_generation.txt' wurde auf der Festplatte nicht gefunden!")
        }

        if (triggerFile != null && !isExplicitlyAllowed) {
            throw IllegalStateException("Triggerdatei 'trigger_archive_asset_generation.txt' ist vorhanden, aber die System-Property '-Drhz.enable.asset.generation=true' fehlt im Gradle-Testprozess!")
        }

        checkNotNull(triggerFile)
        if (!triggerFile.delete()) {
            throw IllegalStateException("Löschen der Triggerdatei '${triggerFile.absolutePath}' fehlgeschlagen. Generierung wird abgebrochen.")
        }

        val fileMap = mutableMapOf<String, ByteArray>()
        val mainAssetsDir = listOf(
            File("src/main/assets"),
            File("app/src/main/assets")
        ).find { it.exists() } ?: File("src/main/assets")

        mainAssetsDir.walkTopDown().filter { it.isFile }.forEach { file ->
            val relPath = file.relativeTo(mainAssetsDir).path.replace('\\', '/')
            fileMap[relPath] = file.readBytes()
        }

        val baseRegistryText = fileMap["id_registry.json"]!!.toString(Charsets.UTF_8)
        val baseRegistry = CentralIdRegistry.fromJsonString(baseRegistryText)

        val regBandsMap = baseRegistry.getAllBands().associateBy { it.bandId }.toMutableMap()
        val regEventsMap = baseRegistry.getAllEvents().associateBy { it.eventId }.toMutableMap()

        // 2. Define all 59 concerts and 40 autograph sessions for 2025
        val rawConcerts = listOf(
            // Wednesday 02.07.2025
            EventSpec("2025-07-02", "15:30", "16:05", "D", "Excrementory Grindfuckers", EventType.BAND),
            EventSpec("2025-07-02", "16:10", "16:45", "R", "Týr", EventType.BAND),
            EventSpec("2025-07-02", "16:50", "17:30", "D", "April Art", EventType.BAND),
            EventSpec("2025-07-02", "17:35", "18:15", "R", "Primal Fear", EventType.BAND),
            EventSpec("2025-07-02", "18:20", "19:05", "D", "Rhapsody of Fire", EventType.BAND),
            EventSpec("2025-07-02", "19:10", "19:55", "R", "Insomnium", EventType.BAND),
            EventSpec("2025-07-02", "20:00", "20:55", "D", "Dark Tranquillity", EventType.BAND),
            EventSpec("2025-07-02", "21:00", "22:00", "R", "Clawfinger", EventType.BAND),
            EventSpec("2025-07-02", "22:05", "23:05", "D", "Apocalyptica", EventType.BAND),
            EventSpec("2025-07-02", "23:10", "00:30", "R", "Saxon", EventType.BAND),
            EventSpec("2025-07-02", "00:35", "01:35", "D", "Soulfly", EventType.BAND),

            // Thursday 03.07.2025
            EventSpec("2025-07-03", "11:50", "12:20", "D", "Deliver the Galaxy", EventType.BAND),
            EventSpec("2025-07-03", "12:25", "13:00", "R", "Asenblut", EventType.BAND),
            EventSpec("2025-07-03", "13:05", "13:45", "D", "Kupfergold", EventType.BAND),
            EventSpec("2025-07-03", "13:50", "14:25", "R", "Mister Misery", EventType.BAND),
            EventSpec("2025-07-03", "14:30", "15:10", "D", "The Gems", EventType.BAND),
            EventSpec("2025-07-03", "15:15", "16:00", "R", "The New Roses", EventType.BAND),
            EventSpec("2025-07-03", "16:05", "16:50", "D", "Green Lung", EventType.BAND),
            EventSpec("2025-07-03", "16:55", "17:45", "R", "Memoriam", EventType.BAND),
            EventSpec("2025-07-03", "17:50", "18:40", "D", "J.B.O.", EventType.BAND),
            EventSpec("2025-07-03", "18:45", "19:35", "R", "Warkings", EventType.BAND),
            EventSpec("2025-07-03", "19:40", "20:30", "D", "Sodom", EventType.BAND),
            EventSpec("2025-07-03", "20:35", "21:35", "R", "Versengold", EventType.BAND),
            EventSpec("2025-07-03", "21:40", "22:55", "D", "King Diamond", EventType.BAND),
            EventSpec("2025-07-03", "23:00", "00:15", "R", "Heaven Shall Burn", EventType.BAND),
            EventSpec("2025-07-03", "00:20", "01:15", "D", "Nachtblut", EventType.BAND),
            EventSpec("2025-07-03", "01:20", "02:00", "R", "Non Est Deus", EventType.BAND),

            // Friday 04.07.2025
            EventSpec("2025-07-04", "11:20", "11:50", "R", "Seasons in Black", EventType.BAND),
            EventSpec("2025-07-04", "11:55", "12:25", "D", "Arctis", EventType.BAND),
            EventSpec("2025-07-04", "12:30", "13:00", "R", "Defects", EventType.BAND),
            EventSpec("2025-07-04", "13:05", "13:40", "D", "Harpyie", EventType.BAND),
            EventSpec("2025-07-04", "13:45", "14:30", "R", "Aephanemer", EventType.BAND),
            EventSpec("2025-07-04", "14:35", "15:20", "D", "Deserted Fear", EventType.BAND),
            EventSpec("2025-07-04", "15:25", "16:10", "R", "Vader", EventType.BAND),
            EventSpec("2025-07-04", "16:15", "17:00", "D", "Draconian", EventType.BAND),
            EventSpec("2025-07-04", "17:05", "17:50", "R", "Any Given Day", EventType.BAND),
            EventSpec("2025-07-04", "17:55", "18:40", "D", "Die Kassierer", EventType.BAND),
            EventSpec("2025-07-04", "18:45", "19:30", "R", "Overkill", EventType.BAND),
            EventSpec("2025-07-04", "19:35", "20:35", "D", "Gloryhammer", EventType.BAND),
            EventSpec("2025-07-04", "20:40", "21:40", "R", "Cradle of Filth", EventType.BAND),
            EventSpec("2025-07-04", "21:45", "22:45", "D", "Mono Inc.", EventType.BAND),
            EventSpec("2025-07-04", "22:50", "00:20", "R", "Powerwolf", EventType.BAND),
            EventSpec("2025-07-04", "00:30", "01:30", "D", "Solstafir", EventType.BAND),

            // Saturday 05.07.2025
            EventSpec("2025-07-05", "11:20", "11:50", "R", "Velvet Rush", EventType.BAND),
            EventSpec("2025-07-05", "11:55", "12:25", "D", "Frozen Crown", EventType.BAND),
            EventSpec("2025-07-05", "12:30", "13:10", "R", "Robse", EventType.BAND),
            EventSpec("2025-07-05", "13:15", "13:55", "D", "Bokassa", EventType.BAND),
            EventSpec("2025-07-05", "14:00", "14:40", "R", "Pro-Pain", EventType.BAND),
            EventSpec("2025-07-05", "14:45", "15:25", "D", "Grand Magus", EventType.BAND),
            EventSpec("2025-07-05", "15:30", "16:10", "R", "Visions of Atlantis", EventType.BAND),
            EventSpec("2025-07-05", "16:15", "17:00", "D", "Avatarium", EventType.BAND),
            EventSpec("2025-07-05", "17:05", "17:50", "R", "Combichrist", EventType.BAND),
            EventSpec("2025-07-05", "17:55", "18:40", "D", "Frog Leap", EventType.BAND),
            EventSpec("2025-07-05", "18:45", "19:30", "R", "Mr. Hurley & die Pulveraffen", EventType.BAND),
            EventSpec("2025-07-05", "19:35", "20:35", "D", "Dragonforce", EventType.BAND),
            EventSpec("2025-07-05", "20:40", "21:40", "R", "Abbath performs Immortal", EventType.BAND),
            EventSpec("2025-07-05", "21:45", "22:45", "D", "ASP", EventType.BAND),
            EventSpec("2025-07-05", "22:45", "00:15", "R", "In Extremo", EventType.BAND),
            EventSpec("2025-07-05", "00:30", "01:30", "D", "Tragedy", EventType.BAND)
        )

        val rawSignings = listOf(
            // Wednesday 02.07.2025
            EventSpec("2025-07-02", "16:15", null, "metal.de-Stand", "Rhapsody of Fire", EventType.SIGNING),
            EventSpec("2025-07-02", "17:00", null, "metal.de-Stand", "Excrementory Grindfuckers", EventType.SIGNING),
            EventSpec("2025-07-02", "18:00", null, "metal.de-Stand", "Dark Tranquillity", EventType.SIGNING),
            EventSpec("2025-07-02", "18:45", null, "metal.de-Stand", "April Art", EventType.SIGNING),
            EventSpec("2025-07-02", "20:00", null, "metal.de-Stand", "Apocalyptica", EventType.SIGNING),

            // Thursday 03.07.2025
            EventSpec("2025-07-03", "12:30", null, "metal.de-Stand", "The Gems", EventType.SIGNING),
            EventSpec("2025-07-03", "13:15", null, "metal.de-Stand", "Deliver the Galaxy", EventType.SIGNING),
            EventSpec("2025-07-03", "14:20", null, "metal.de-Stand", "Asenblut", EventType.SIGNING),
            EventSpec("2025-07-03", "14:55", null, "metal.de-Stand", "Mister Misery", EventType.SIGNING),
            EventSpec("2025-07-03", "15:30", null, "metal.de-Stand", "Kupfergold", EventType.SIGNING),
            EventSpec("2025-07-03", "17:00", null, "Hot Shot Records Stand", "Heaven Shall Burn", EventType.SIGNING),
            EventSpec("2025-07-03", "17:05", null, "metal.de-Stand", "The New Roses", EventType.SIGNING),
            EventSpec("2025-07-03", "17:40", null, "metal.de-Stand", "Versengold", EventType.SIGNING),
            EventSpec("2025-07-03", "18:10", null, "metal.de-Stand", "Green Lung", EventType.SIGNING),
            EventSpec("2025-07-03", "19:10", null, "metal.de-Stand", "J.B.O.", EventType.SIGNING),
            EventSpec("2025-07-03", "19:55", null, "metal.de-Stand", "Warkings", EventType.SIGNING),
            EventSpec("2025-07-03", "21:00", null, "metal.de-Stand", "Sodom", EventType.SIGNING),
            EventSpec("2025-07-03", "21:45", null, "metal.de-Stand", "Nachtblut", EventType.SIGNING),

            // Friday 04.07.2025
            EventSpec("2025-07-04", "12:20", null, "metal.de-Stand", "Deserted Fear", EventType.SIGNING),
            EventSpec("2025-07-04", "13:00", null, "metal.de-Stand", "Vader", EventType.SIGNING),
            EventSpec("2025-07-04", "14:00", null, "metal.de-Stand", "Cradle of Filth", EventType.SIGNING),
            EventSpec("2025-07-04", "14:30", null, "metal.de-Stand", "Seasons in Black", EventType.SIGNING),
            EventSpec("2025-07-04", "15:30", null, "metal.de-Stand", "Aephanemer", EventType.SIGNING),
            EventSpec("2025-07-04", "16:15", null, "metal.de-Stand", "Gloryhammer", EventType.SIGNING),
            EventSpec("2025-07-04", "17:45", null, "metal.de-Stand", "Harpyie", EventType.SIGNING),
            EventSpec("2025-07-04", "19:15", null, "metal.de-Stand", "Draconian", EventType.SIGNING),
            EventSpec("2025-07-04", "22:05", null, "metal.de-Stand", "Defects", EventType.SIGNING),
            EventSpec("2025-07-04", "22:50", null, "metal.de-Stand", "Solstafir", EventType.SIGNING),

            // Saturday 05.07.2025
            EventSpec("2025-07-05", "13:00", null, "metal.de-Stand", "Combichrist", EventType.SIGNING),
            EventSpec("2025-07-05", "13:30", null, "metal.de-Stand", "Frozen Crown", EventType.SIGNING),
            EventSpec("2025-07-05", "14:00", null, "metal.de-Stand", "Robse", EventType.SIGNING),
            EventSpec("2025-07-05", "14:40", null, "metal.de-Stand", "Mr. Hurley & die Pulveraffen", EventType.SIGNING),
            EventSpec("2025-07-05", "15:20", null, "metal.de-Stand", "Bokassa", EventType.SIGNING),
            EventSpec("2025-07-05", "15:55", null, "metal.de-Stand", "Frog Leap", EventType.SIGNING),
            EventSpec("2025-07-05", "16:30", null, "metal.de-Stand", "Grand Magus", EventType.SIGNING),
            EventSpec("2025-07-05", "17:00", null, "metal.de-Stand", "Pro-Pain", EventType.SIGNING),
            EventSpec("2025-07-05", "18:00", null, "metal.de-Stand", "Avatarium", EventType.SIGNING),
            EventSpec("2025-07-05", "18:45", null, "metal.de-Stand", "Visions of Atlantis", EventType.SIGNING),
            EventSpec("2025-07-05", "19:25", null, "metal.de-Stand", "In Extremo", EventType.SIGNING),
            EventSpec("2025-07-05", "20:45", null, "metal.de-Stand", "Tragedy", EventType.SIGNING)
        )

        // Validate total counts
        check(rawConcerts.size == 59) { "Expected 59 concerts in 2025, but got ${rawConcerts.size}" }
        check(rawSignings.size == 40) { "Expected 40 signings in 2025, but got ${rawSignings.size}" }

        val all2025Events = rawConcerts + rawSignings

        fun stageName(code: String): String = when (code) {
            "D" -> "Dark Stage"
            "R" -> "Rock Stage"
            else -> code
        }

        fun calculateIsoDateTime(dayDate: String, timeHHMM: String): String {
            val (h, m) = timeHHMM.split(":").map { it.toInt() }
            val baseLocalDate = java.time.LocalDate.parse(dayDate)
            val actualDate = if (h < 6) baseLocalDate.plusDays(1) else baseLocalDate
            return "${actualDate}T${String.format("%02d", h)}:${String.format("%02d", m)}:00"
        }

        // Map bands and events
        val mainBandsArray = JSONArray(fileMap["bands.json"]!!.toString(Charsets.UTF_8))
        val existingBandsByCanonicalName = mutableMapOf<String, String>()

        for (i in 0 until mainBandsArray.length()) {
            val bObj = mainBandsArray.getJSONObject(i)
            existingBandsByCanonicalName[bObj.getString("name")] = bObj.getString("bandId")
        }

        val bandIdToName = mutableMapOf<String, String>()
        val eventsArray = JSONArray()

        val concertSlots = mutableMapOf<String, Int>()
        val signingSlots = mutableMapOf<String, Int>()

        for (spec in all2025Events) {
            val bandName = spec.bandName
            val bandId = if (bandName in setOf("Týr", "Tyr")) {
                "band_tyr"
            } else {
                existingBandsByCanonicalName.getOrPut(bandName) {
                    StableIdGenerator.generateBandId(bandName)
                }
            }
            bandIdToName[bandId] = bandName

            if (!regBandsMap.containsKey(bandId)) {
                val aliases = if (bandName in setOf("Týr", "Tyr")) listOf("Týr", "Tyr", "band_t_r") else listOf(bandName)
                regBandsMap[bandId] = RegisteredBandIdentity(
                    bandId = bandId,
                    canonicalName = bandName,
                    internalSourceKey = "src_rhz_2025_$bandId",
                    knownAliases = aliases,
                    requiresManualReview = false
                )
            }

            val slotIndex = if (spec.type == EventType.BAND) {
                val idx = (concertSlots[bandId] ?: 0) + 1
                concertSlots[bandId] = idx
                idx
            } else {
                val idx = (signingSlots[bandId] ?: 0) + 1
                signingSlots[bandId] = idx
                idx
            }

            val eventId = StableIdGenerator.generateEventId("rhz-2025", bandId, spec.type, slotIndex)

            regEventsMap[eventId] = RegisteredEventIdentity(
                eventId = eventId,
                festivalId = "rhz-2025",
                bandId = bandId,
                type = spec.type,
                slotIndex = slotIndex
            )

            val startTimeIso = calculateIsoDateTime(spec.dayDate, spec.startStr)
            val endTimeIso = if (spec.endStr != null) calculateIsoDateTime(spec.dayDate, spec.endStr) else JSONObject.NULL

            val eObj = JSONObject().apply {
                put("eventId", eventId)
                put("bandId", bandId)
                put("festivalId", "rhz-2025")
                put("type", spec.type.name)
                put("status", "SCHEDULED")
                put("dayDate", spec.dayDate)
                put("startTime", startTimeIso)
                put("endTime", endTimeIso)
                put("stage", stageName(spec.stageCode))
                put("sources", JSONArray())
            }
            eventsArray.put(eObj)
        }

        // 3. Update bands.json in memory
        val finalBandsArray = JSONArray()
        val writtenBandIds = mutableSetOf<String>()

        for (i in 0 until mainBandsArray.length()) {
            val bObj = mainBandsArray.getJSONObject(i)
            writtenBandIds.add(bObj.getString("bandId"))
            finalBandsArray.put(bObj)
        }

        for ((bId, bName) in bandIdToName) {
            if (!writtenBandIds.contains(bId)) {
                writtenBandIds.add(bId)
                val research = FestivalDataPackageGenerator.BAND_RESEARCH_DATA[bName.lowercase()]
                val newBandObj = JSONObject().apply {
                    put("bandId", bId)
                    put("name", bName)
                    if (research?.countryCode != null) put("countryCode", research.countryCode)
                    if (research?.country != null) put("country", research.country)
                    if (research?.foundedYear != null) put("foundedYear", research.foundedYear)
                    if (research?.genre != null) put("genre", research.genre)
                    put("subgenres", JSONArray(research?.subgenres ?: emptyList<String>()))
                    if (research?.description?.isNotBlank() == true) put("description", research.description)
                    if (research?.trivia?.isNotBlank() == true) put("trivia", research.trivia)
                    if (research?.spotifyId != null) {
                        put("spotifyId", research.spotifyId)
                        put("spotifyUrl", "https://open.spotify.com/artist/${research.spotifyId}")
                    }
                    val altNames = if (bName in setOf("Týr", "Tyr")) listOf("Týr", "Tyr") else listOf(bName)
                    put("alternativeNames", JSONArray(altNames))
                    put("images", JSONArray())
                    put("sources", JSONArray().apply {
                        if (bName.lowercase() == "arch enemy") {
                            put(JSONObject().apply {
                                put("sourceId", "src_band_arch_enemy_spotify")
                                put("sourceName", "Spotify Artist Profile - Arch Enemy")
                                put("url", "https://open.spotify.com/artist/0DCw6lHkzh9t7f8Hb4Z0Sx")
                            })
                            put(JSONObject().apply {
                                put("sourceId", "src_band_arch_enemy_official")
                                put("sourceName", "Arch Enemy Official Website")
                                put("url", "https://www.archenemy.net/")
                            })
                        } else if (bName.lowercase() in setOf("týr", "tyr")) {
                            put(JSONObject().apply {
                                put("sourceId", "src_band_tyr_spotify")
                                put("sourceName", "Spotify Artist Profile - Týr")
                                put("url", "https://open.spotify.com/artist/6TmGNPW2oDM5uaXBILozGa")
                            })
                            put(JSONObject().apply {
                                put("sourceId", "src_band_tyr_official")
                                put("sourceName", "Týr Official Website")
                                put("url", "https://www.tyr.fo/")
                            })
                        } else {
                            put(JSONObject().apply {
                                put("sourceId", "src_band_${bId}_official")
                                put("sourceName", "ROCKHARZ Festival - Künstlerverzeichnis")
                                put("url", "https://www.rockharz-festival.com/bands")
                            })
                        }
                    })
                }
                finalBandsArray.put(newBandObj)
            }
        }

        fileMap["bands.json"] = finalBandsArray.toString(2).toByteArray(Charsets.UTF_8)

        // 4. Update id_registry.json in memory
        val updatedRegistry = CentralIdRegistry(
            version = 1,
            initialBands = regBandsMap.values.toList(),
            initialEvents = regEventsMap.values.toList()
        )
        fileMap["id_registry.json"] = updatedRegistry.toJsonString().toByteArray(Charsets.UTF_8)

        // 5. Create festival_2025.json in memory
        val festival2025Obj = JSONObject().apply {
            put("festivalId", "rhz-2025")
            put("year", 2025)
            put("name", "ROCKHARZ 2025")
            put("startDate", "2025-07-02")
            put("endDate", "2025-07-05")
            put("timeZone", "Europe/Berlin")
            put("programStatus", "ARCHIVED")
            put("bandIds", JSONArray(bandIdToName.keys.toList()))
            val eventIdsList = (0 until eventsArray.length()).map { eventsArray.getJSONObject(it).getString("eventId") }.distinct()
            put("eventIds", JSONArray(eventIdsList))
            put("themePresetId", FestivalThemeCatalog.ROCKHARZ_2025.themeId)
            put("dataVersion", 1)
            put("sources", JSONArray())
            put("events", eventsArray)
        }

        val festival2025Bytes = festival2025Obj.toString(2).toByteArray(Charsets.UTF_8)
        fileMap["json/festival_2025.json"] = festival2025Bytes

        // 5b. Update themes.json in memory (alle Produktiv-Themes + Jahresdesign 2025)
        val archiveThemesJson = FestivalDataPackageGenerator
            .serializeThemePresets(FestivalThemeCatalog.archivePackagePresets())
            .toString(2)
        fileMap["themes.json"] = archiveThemesJson.toByteArray(Charsets.UTF_8)

        // 6. Update manifest.json in memory
        val festival2025Sha = FestivalDataPackageValidator.computeSha256(festival2025Bytes)
        val festival2026Bytes = fileMap["json/festival_2026.json"]!!
        val festival2026Sha = FestivalDataPackageValidator.computeSha256(festival2026Bytes)
        val festival2027Bytes = fileMap["json/festival_2027.json"]!!
        val festival2027Sha = FestivalDataPackageValidator.computeSha256(festival2027Bytes)

        val manifestObj = JSONObject().apply {
            put("schemaVersion", 1)
            put("latestYear", 2027)
            put("years", JSONArray().apply {
                put(JSONObject().apply {
                    put("festivalId", "rhz-2027")
                    put("year", 2027)
                    put("dataVersion", 1)
                    put("dataUrl", "json/festival_2027.json")
                    put("checksumSha256", festival2027Sha)
                })
                put(JSONObject().apply {
                    put("festivalId", "rhz-2026")
                    put("year", 2026)
                    put("dataVersion", 1)
                    put("dataUrl", "json/festival_2026.json")
                    put("checksumSha256", festival2026Sha)
                })
                put(JSONObject().apply {
                    put("festivalId", "rhz-2025")
                    put("year", 2025)
                    put("dataVersion", 1)
                    put("dataUrl", "json/festival_2025.json")
                    put("checksumSha256", festival2025Sha)
                })
            })
        }

        val manifestBytes = manifestObj.toString(2).toByteArray(Charsets.UTF_8)
        fileMap["manifest.json"] = manifestBytes

        // 7. Compute checksums
        val checksums = mutableMapOf<String, String>()
        val manifestSha = FestivalDataPackageValidator.computeSha256(manifestBytes)
        checksums["manifest.json"] = manifestSha

        for ((relPath, bytes) in fileMap) {
            if (relPath != "manifest.json") {
                checksums[relPath] = FestivalDataPackageValidator.computeSha256(bytes)
            }
        }

        // 8. Validate whole package in memory BEFORE writing
        val validationResult = FestivalDataPackageValidator.validatePackageFiles(
            fileMap = fileMap,
            expectedManifestSha256 = manifestSha,
            expectedPackageChecksums = checksums
        )

        if (validationResult is PackageValidationResult.Error) {
            println("VALIDATION ERRORS IN ARCHIVE GENERATOR: ${validationResult.errors}")
        }
        assertTrue("Generiertes Archivpaket muss 100% valide sein", validationResult is PackageValidationResult.Success)

        // 9. Write validated files to disk
        val assetsDir = listOf(
            File("src/archiveTest/assets"),
            File("app/src/archiveTest/assets")
        ).find { it.exists() || it.parentFile?.exists() == true } ?: File("src/archiveTest/assets")
        assetsDir.mkdirs()
        for ((relPath, bytes) in fileMap) {
            val outFile = File(assetsDir, relPath)
            outFile.parentFile?.mkdirs()
            outFile.writeBytes(bytes)
        }

        System.err.println("=== GENERATED ARCHIVE CHECKSUMS ===")
        System.err.println("EXPECTED_MANIFEST_SHA256 = \"$manifestSha\"")
        for ((relPath, sha) in checksums) {
            System.err.println("\"$relPath\" to \"$sha\",")
        }

        println("=== ARCHIVE TEST CHECKSUMS ===")
        println("EXPECTED_MANIFEST_SHA256 = \"$manifestSha\"")
        println("CHECKSUMS_MAP:")
        for ((path, sha) in checksums) {
            println("\"$path\" to \"$sha\",")
        }

        println("Archive test assets successfully generated and validated at ${assetsDir.absolutePath}")

    }
}

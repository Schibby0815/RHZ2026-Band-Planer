package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.FestivalEvent
import com.rhz2026bandplaner.data.Legacy2026IdentitySeed
import com.rhz2026bandplaner.data.PackageValidationResult
import com.rhz2026bandplaner.data.RegisteredBandIdentity
import com.rhz2026bandplaner.data.RegisteredEventIdentity
import com.rhz2026bandplaner.data.rockharz2026Bands
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class Original2026DataParityTest {

    private fun createOriginalPackage(): MutableMap<String, ByteArray> {
        val registry = Legacy2026IdentitySeed.createCentralIdRegistry()
        val registryJson = registry.toJsonString()
        val seedMap = Legacy2026IdentitySeed.LEGACY_TO_NEW_EVENT_ID_MAP
        val regEventsMap: Map<String, RegisteredEventIdentity> = registry.getAllEvents().associateBy { it.eventId }
        val regBandsMap: Map<String, RegisteredBandIdentity> = registry.getAllBands().associateBy { it.bandId }

        val bandsArray = JSONArray()
        for (b in registry.getAllBands()) {
            val originalBand = rockharz2026Bands.find { orig ->
                val cleanedOrigName = orig.name.replace(Regex("\\s*\\(Signing\\)$", RegexOption.IGNORE_CASE), "").trim()
                cleanedOrigName.equals(b.canonicalName, ignoreCase = true)
            }

            val bObj = JSONObject()
            bObj.put("bandId", b.bandId)
            bObj.put("name", b.canonicalName)
            val isoCode = b.countryCode ?: emojiToIsoCountryCode(originalBand?.countryEmoji)
            if (isoCode != null) {
                bObj.put("countryCode", isoCode)
            }
            if (b.musicBrainzId != null) bObj.put("musicBrainzId", b.musicBrainzId)
            if (b.spotifyId != null) bObj.put("spotifyId", b.spotifyId)
            if (b.wikidataId != null) bObj.put("wikidataId", b.wikidataId)
            bObj.put("alternativeNames", JSONArray(b.knownAliases))
            if (!originalBand?.countryName.isNullOrBlank()) bObj.put("country", originalBand?.countryName)
            if (!originalBand?.genre.isNullOrBlank()) bObj.put("genre", originalBand?.genre)
            if (originalBand?.foundedYear != null && originalBand.foundedYear.toIntOrNull() != null) {
                bObj.put("foundedYear", originalBand.foundedYear.toInt())
            }
            bObj.put("subgenres", JSONArray())
            bObj.put("images", JSONArray())
            bObj.put("sources", JSONArray())
            bandsArray.put(bObj)
        }
        val bandsJson = bandsArray.toString(2)

        val eventsArray = JSONArray()
        for (orig in rockharz2026Bands) {
            val newEventId = seedMap[orig.id] ?: throw AssertionError("Keine Zuordnung für Original-Event '${orig.id}' (${orig.name}) in LEGACY_TO_NEW_EVENT_ID_MAP gefunden.")
            val regEvent = regEventsMap[newEventId] ?: throw AssertionError("Referenziertes Registry-Event '$newEventId' für Original-Event '${orig.id}' nicht gefunden.")
            val regBand = regBandsMap[regEvent.bandId] ?: throw AssertionError("Referenzierte Registry-Band '${regEvent.bandId}' für Event '$newEventId' nicht gefunden.")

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
        yearObj.put("publishedAt", "2026-07-05T00:00:00Z")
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

        val themesArr = JSONArray()
        val themeObj = JSONObject()
        themeObj.put("themeId", "theme_rockharz_2026")
        themeObj.put("name", "ROCKHARZ 2026 Theme")
        themeObj.put("festivalYearRef", 2026)
        val colorsObj = JSONObject().apply {
            put("background", "#F4F6F4")
            put("surface", "#FFFFFF")
            put("primaryText", "#1A241A")
            put("secondaryText", "#4A5D4A")
            put("accent", "#1B5E20")
            put("warning", "#A02000")
            put("error", "#B71C1C")
        }
        themeObj.put("lightColors", colorsObj)
        themeObj.put("darkColors", colorsObj)
        themesArr.put(themeObj)
        val themesJson = themesArr.toString(2)

        val changelogArr = JSONArray()
        val chgObj = JSONObject()
        chgObj.put("changeId", "chg_001")
        chgObj.put("festivalId", "rhz-2026")
        chgObj.put("dataVersion", 1)
        chgObj.put("timestamp", "2026-07-01T12:00:00Z")
        chgObj.put("type", "NEW_BAND")
        chgObj.put("bandId", registry.getAllBands().first().bandId)
        changelogArr.put(chgObj)
        val changelogJson = changelogArr.toString(2)

        return mutableMapOf(
            "manifest.json" to manifestJson.toByteArray(Charsets.UTF_8),
            "bands.json" to bandsJson.toByteArray(Charsets.UTF_8),
            "themes.json" to themesJson.toByteArray(Charsets.UTF_8),
            "id_registry.json" to registryJson.toByteArray(Charsets.UTF_8),
            "changelog.json" to changelogJson.toByteArray(Charsets.UTF_8),
            "json/festival_2026.json" to festival2026Bytes
        )
    }

    private fun getChecksumMap(pkg: Map<String, ByteArray>): Map<String, String> {
        val checksums = mutableMapOf<String, String>()
        pkg["bands.json"]?.let { checksums["bands.json"] = FestivalDataPackageValidator.computeSha256(it) }
        pkg["themes.json"]?.let { checksums["themes.json"] = FestivalDataPackageValidator.computeSha256(it) }
        pkg["id_registry.json"]?.let { checksums["id_registry.json"] = FestivalDataPackageValidator.computeSha256(it) }
        if (pkg.containsKey("changelog.json")) {
            pkg["changelog.json"]?.let { checksums["changelog.json"] = FestivalDataPackageValidator.computeSha256(it) }
        }
        return checksums
    }

    private fun getManifestSha(pkg: Map<String, ByteArray>): String {
        return FestivalDataPackageValidator.computeSha256(pkg["manifest.json"]!!)
    }

    // 1. Exakter Abgleich aller 58 Künstler und 96 Events einzeln gegen das Original
    @Test
    fun testOriginal2026DataParity_countsAndImportMatch100Percent() {
        val pkg = createOriginalPackage()
        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg)

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Paket aus 2026er Originaldaten muss zu 100 % valide sein: $res", res is PackageValidationResult.Success)
        val success = res as PackageValidationResult.Success

        val (_, events) = success.yearDataList.first()
        val bands = success.bands

        val parityReport = performParityComparison(bands, events, "original_parity_report.txt")
        assertTrue("Paritätsabgleich muss zu 100% erfolgreich sein. Abweichungen: ${parityReport.mismatches}", parityReport.isParity100Percent)
        assertEquals("Exakt 56 Konzerte erwartet", 56, parityReport.concertCount)
        assertEquals("Exakt 40 Autogrammstunden erwartet", 40, parityReport.signingCount)
        assertEquals("Exakt 96 Events erwartet", 96, parityReport.totalEventsCount)
        assertEquals("Exakt 58 Künstler erwartet", 58, parityReport.totalBandsCount)
        assertEquals("Exakt 96 Event-Berichtszeilen erwartet", 96, parityReport.eventLines.size)
        assertEquals("Exakt 58 Künstler-Berichtszeilen erwartet", 58, parityReport.bandLines.size)
    }

    @Test
    fun testProductiveAssetRepositoryParity_100PercentSuccess() {
        val repository = com.rhz2026bandplaner.data.AssetFestivalRepository(
            assetStreamProvider = { path ->
                val f = java.io.File("src/main/assets", path)
                if (f.exists()) f.inputStream() else null
            }
        )
        val res = repository.loadBundledPackage()
        assertTrue("Produktives Repository muss valide sein: $res", res is com.rhz2026bandplaner.data.RepositoryResult.Success)
        val success = res as com.rhz2026bandplaner.data.RepositoryResult.Success
        val (_, events) = success.yearDataList.first { it.first.year == 2026 }
        val bands2026 = success.bands.filter { b -> events.any { e -> e.bandId == b.bandId } }

        val parityReport = performParityComparison(
            bands = bands2026,
            events = events,
            reportFileName = "repository_parity_report.txt",
            allowPhase09BEnrichments = true,
        )
        assertTrue("Repository-Paritätsabgleich muss zu 100% erfolgreich sein. Abweichungen: ${parityReport.mismatches}", parityReport.isParity100Percent)
        assertEquals(56, parityReport.concertCount)
        assertEquals(40, parityReport.signingCount)
        assertEquals(96, parityReport.totalEventsCount)
        assertEquals(58, parityReport.totalBandsCount)
    }

    // 2. Negativtest: Einzelne Event-Mutation wird von derselben Vergleichsfunktion erkannt
    @Test
    fun testParityCheck_detectsSingleEventMutation() {
        val pkg = createOriginalPackage()

        // Manipuliere Startzeit von Heavysaurus Konzert um 15 Minuten in json/festival_2026.json
        val yearText = pkg["json/festival_2026.json"]!!.toString(Charsets.UTF_8)
        val yearObj = JSONObject(yearText)
        val evtsArr = yearObj.getJSONArray("events")
        val heavysaurusEvtObj = evtsArr.getJSONObject(0)

        // Mutierte Startzeit
        heavysaurusEvtObj.put("startTime", "2026-07-01T15:45:00")

        val newYearBytes = yearObj.toString(2).toByteArray(Charsets.UTF_8)
        val newYearSha = FestivalDataPackageValidator.computeSha256(newYearBytes)
        pkg["json/festival_2026.json"] = newYearBytes

        // Manifest-Prüfsumme anpassen, damit das Paket die Paketvalidierung passiert
        val manifestObj = JSONObject(pkg["manifest.json"]!!.toString(Charsets.UTF_8))
        manifestObj.getJSONArray("years").getJSONObject(0).put("checksumSha256", newYearSha)
        pkg["manifest.json"] = manifestObj.toString(2).toByteArray(Charsets.UTF_8)

        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg)

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue(res is PackageValidationResult.Success)
        val success = res as PackageValidationResult.Success
        val (_, events) = success.yearDataList.first()

        val parityReport = performParityComparison(success.bands, events, "original_parity_mutation_report.txt")
        assertFalse("Paritätsabgleich muss mutiertes Event als Abweichung erkennen", parityReport.isParity100Percent)
        assertTrue("Fehlermeldung muss Startzeit-Mismatch für Heavysaurus melden", parityReport.mismatches.any { it.contains("Startzeit mismatch") || it.contains("Heavysaurus") })
    }

    // 3. Prüfe Auftritte über Mitternacht und 06:00-Uhr-Tagesgrenze
    @Test
    fun testMidnightPerformances_andCutoffRule() {
        val steveSeagulls = rockharz2026Bands.find { it.name == "Steve 'N' Seagulls" && it.type == EventType.BAND }
        assertNotNull("Steve 'N' Seagulls muss in den Originaldaten existieren", steveSeagulls)

        assertEquals(LocalDateTime.of(2026, 7, 2, 0, 10), steveSeagulls!!.startTime)

        val festivalDate = if (steveSeagulls.startTime!!.toLocalTime().isBefore(LocalTime.of(6, 0))) {
            steveSeagulls.startTime!!.toLocalDate().minusDays(1)
        } else {
            steveSeagulls.startTime!!.toLocalDate()
        }

        assertEquals(LocalDate.of(2026, 7, 1), festivalDate)
    }

    companion object {
        fun emojiToIsoCountryCode(emoji: String?): String? {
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
                else -> if (emoji.matches(Regex("^[A-Z]{2}$"))) emoji else emoji
            }
        }

        data class ParityReport(
            val isParity100Percent: Boolean,
            val concertCount: Int,
            val signingCount: Int,
            val totalEventsCount: Int,
            val totalBandsCount: Int,
            val eventLines: List<String>,
            val bandLines: List<String>,
            val mismatches: List<String>,
            val reportText: String
        )

        fun performParityComparison(
            bands: List<com.rhz2026bandplaner.data.Band>,
            events: List<FestivalEvent>,
            reportFileName: String = "original_parity_report.txt",
            allowPhase09BEnrichments: Boolean = false,
        ): ParityReport {
            val mismatches = mutableListOf<String>()
            val concertCount = events.count { it.type == EventType.BAND }
            val signingCount = events.count { it.type == EventType.SIGNING }

            if (concertCount != 56) mismatches.add("Anzahl Konzerte weicht ab: Erwartet 56, IST $concertCount")
            if (signingCount != 40) mismatches.add("Anzahl Autogrammstunden weicht ab: Erwartet 40, IST $signingCount")
            if (events.size != 96) mismatches.add("Gesamtzahl Events weicht ab: Erwartet 96, IST ${events.size}")
            if (bands.size != 58) mismatches.add("Gesamtzahl Künstler weicht ab: Erwartet 58, IST ${bands.size}")

            val seedMap = Legacy2026IdentitySeed.LEGACY_TO_NEW_EVENT_ID_MAP
            val registry = Legacy2026IdentitySeed.createCentralIdRegistry()
            val regEventsMap = registry.getAllEvents().associateBy { it.eventId }
            val regBandsMap = registry.getAllBands().associateBy { it.bandId }
            val importedEventsMap = events.associateBy { it.eventId }
            val importedBandsMap = bands.associateBy { it.bandId }

            val eventLines = mutableListOf<String>()
            var eventIndex = 1

            for (orig in rockharz2026Bands) {
                val expectedEventId = seedMap[orig.id]
                if (expectedEventId == null) {
                    mismatches.add("Original-Event '${orig.id}' (${orig.name}) nicht in LEGACY_TO_NEW_EVENT_ID_MAP")
                    continue
                }
                val expectedRegEvent = regEventsMap[expectedEventId]
                val expectedRegBand = expectedRegEvent?.let { regBandsMap[it.bandId] }
                val importedEvt = importedEventsMap[expectedEventId]

                if (importedEvt == null) {
                    mismatches.add("Importiertes Event '$expectedEventId' für Original '${orig.id}' fehlt")
                    eventLines.add(String.format("[EVENT %02d/96] ID: %s | Match: FEHLT", eventIndex++, expectedEventId))
                    continue
                }

                val importedBand = importedBandsMap[importedEvt.bandId]
                val expectedCleanName = orig.name.replace(Regex("\\s*\\(Signing\\)$", RegexOption.IGNORE_CASE), "").trim()

                var evtMatches = true
                val evtIssueSb = StringBuilder()

                val expectedFestivalDate = if (orig.startTime!!.toLocalTime().isBefore(LocalTime.of(6, 0))) {
                    orig.startTime!!.toLocalDate().minusDays(1)
                } else {
                    orig.startTime!!.toLocalDate()
                }

                if (importedEvt.dayDate != expectedFestivalDate.toString()) {
                    evtMatches = false
                    evtIssueSb.append("FestivalTag mismatch ($expectedFestivalDate vs ${importedEvt.dayDate}); ")
                }

                if (expectedRegBand != null && importedEvt.bandId != expectedRegBand.bandId) {
                    evtMatches = false
                    evtIssueSb.append("BandID mismatch (Erwartet ${expectedRegBand.bandId}, IST ${importedEvt.bandId}); ")
                }
                if (importedBand == null || !importedBand.name.equals(expectedCleanName, ignoreCase = true)) {
                    evtMatches = false
                    evtIssueSb.append("Künstlername mismatch (Erwartet '$expectedCleanName', IST '${importedBand?.name}'); ")
                }
                if (importedEvt.type != orig.type) {
                    evtMatches = false
                    evtIssueSb.append("Typ mismatch (${orig.type} vs ${importedEvt.type}); ")
                }
                if (importedEvt.startTime != orig.startTime!!) {
                    evtMatches = false
                    evtIssueSb.append("Startzeit mismatch (${orig.startTime!!} vs ${importedEvt.startTime}); ")
                }
                if (importedEvt.endTime != orig.endTime!!) {
                    evtMatches = false
                    evtIssueSb.append("Endzeit mismatch (${orig.endTime!!} vs ${importedEvt.endTime}); ")
                }
                if (importedEvt.stage != orig.stage) {
                    evtMatches = false
                    evtIssueSb.append("Bühne mismatch (${orig.stage} vs ${importedEvt.stage}); ")
                }

                if (!evtMatches) {
                    mismatches.add("Event '$expectedEventId': ${evtIssueSb.toString().trim()}")
                }

                val statusStr = if (evtMatches) "OK" else "ABWEICHUNG (${evtIssueSb.toString().trim()})"
                eventLines.add(
                    String.format(
                        "[EVENT %02d/96] ID: %s | LegacyID: %s | BandID: %s | Name: %s | Typ: %s | Stage: %s | Start: %s | End: %s | Status: %s",
                        eventIndex++,
                        importedEvt.eventId,
                        orig.id,
                        importedEvt.bandId,
                        importedBand?.name ?: expectedCleanName,
                        importedEvt.type.name,
                        importedEvt.stage ?: "N/A",
                        importedEvt.startTime,
                        importedEvt.endTime,
                        statusStr
                    )
                )
            }

            val bandLines = mutableListOf<String>()
            var bandIndex = 1

            for (regBand in registry.getAllBands()) {
                val importedBand = importedBandsMap[regBand.bandId]

                val origBandsForThisIdentity = rockharz2026Bands.filter { orig ->
                    seedMap[orig.id]?.let { evtId -> regEventsMap[evtId]?.bandId } == regBand.bandId
                }
                val origConcertBand = origBandsForThisIdentity.find { it.type == EventType.BAND } ?: origBandsForThisIdentity.firstOrNull()

                val expectedName = regBand.canonicalName
                // Dokumentierte Phase-09B-Korrekturen & Ergänzungen für gebündelte Assets
                // (ohne Änderung von IDs/Namen/Terminen):
                // - band_grabenschlampen & band_ernie_fleetenkieker: fehlende Herkunft/Genre ergänzt
                // - band_dogma: fehlerhafte Legacy-Angaben ("Italien"/IT/2021) auf belegte Fakten ("International"/null/2019) korrigiert
                // - band_die_habenichtse: Gründungsjahr 2013 (Debütalbum) auf belegtes Gründungsjahr 2012 (Wikidata Q123138846 / dewiki / Bandseite) korrigiert
                val expectedCountry = if (allowPhase09BEnrichments) {
                    when (regBand.bandId) {
                        "band_grabenschlampen", "band_ernie_fleetenkieker" -> "Deutschland"
                        "band_dogma" -> "International"
                        else -> origConcertBand?.countryName?.takeIf { it.isNotBlank() }
                    }
                } else {
                    origConcertBand?.countryName?.takeIf { it.isNotBlank() }
                }
                val expectedCountryCode = if (allowPhase09BEnrichments) {
                    when (regBand.bandId) {
                        "band_grabenschlampen", "band_ernie_fleetenkieker" -> "DE"
                        "band_dogma" -> null
                        else -> regBand.countryCode ?: emojiToIsoCountryCode(origConcertBand?.countryEmoji)
                    }
                } else {
                    regBand.countryCode ?: emojiToIsoCountryCode(origConcertBand?.countryEmoji)
                }
                val expectedGenre = if (allowPhase09BEnrichments) {
                    when (regBand.bandId) {
                        "band_grabenschlampen" -> "Festival-Crew / Autogrammstunde"
                        "band_ernie_fleetenkieker" -> "Metal-YouTuber & Autor"
                        else -> origConcertBand?.genre?.takeIf { it.isNotBlank() }
                    }
                } else {
                    origConcertBand?.genre?.takeIf { it.isNotBlank() }
                }
                val expectedFoundedYear = if (allowPhase09BEnrichments) {
                    when (regBand.bandId) {
                        "band_dogma" -> 2019
                        "band_die_habenichtse" -> 2012
                        else -> origConcertBand?.foundedYear?.toIntOrNull()
                    }
                } else {
                    origConcertBand?.foundedYear?.toIntOrNull()
                }

                if (importedBand == null) {
                    mismatches.add("Importierte Band '${regBand.bandId}' fehlt")
                    bandLines.add(String.format("[ARTIST %02d/58] ID: %s | Status: FEHLT", bandIndex++, regBand.bandId))
                    continue
                }

                var bandMatches = true
                val bandIssueSb = StringBuilder()

                if (importedBand.name != expectedName) {
                    bandMatches = false
                    bandIssueSb.append("Name mismatch ('$expectedName' vs '${importedBand.name}'); ")
                }
                if (importedBand.country != expectedCountry) {
                    bandMatches = false
                    bandIssueSb.append("Herkunft mismatch ('$expectedCountry' vs '${importedBand.country}'); ")
                }
                if (importedBand.countryCode != expectedCountryCode) {
                    bandMatches = false
                    bandIssueSb.append("Länderkennzeichen mismatch ('$expectedCountryCode' vs '${importedBand.countryCode}'); ")
                }
                if (importedBand.genre != expectedGenre) {
                    bandMatches = false
                    bandIssueSb.append("Genre mismatch ('$expectedGenre' vs '${importedBand.genre}'); ")
                }
                if (importedBand.foundedYear != expectedFoundedYear) {
                    bandMatches = false
                    bandIssueSb.append("Gründungsjahr mismatch ($expectedFoundedYear vs ${importedBand.foundedYear}); ")
                }

                val assignedEventIds = events.filter { it.bandId == regBand.bandId }.map { it.eventId }

                if (!bandMatches) {
                    mismatches.add("Band '${regBand.bandId}': ${bandIssueSb.toString().trim()}")
                }

                val statusStr = if (bandMatches) "OK" else "ABWEICHUNG (${bandIssueSb.toString().trim()})"
                bandLines.add(
                    String.format(
                        "[ARTIST %02d/58] BandID: %s | Name: %s | Herkunft: %s | Code/Emoji: %s | Genre: %s | Gründungsjahr: %s | AssignedEvents: %s | Status: %s",
                        bandIndex++,
                        importedBand.bandId,
                        importedBand.name,
                        importedBand.country ?: "N/A",
                        importedBand.countryCode ?: "N/A",
                        importedBand.genre ?: "N/A",
                        importedBand.foundedYear?.toString() ?: "N/A",
                        assignedEventIds.joinToString(",", "[", "]"),
                        statusStr
                    )
                )
            }

            val reportSb = StringBuilder()
            reportSb.appendLine("==========================================================================================")
            reportSb.appendLine("                   ORIGINAL 2026 DATA PARITY REPORT (ROCKHARZ 2026)")
            reportSb.appendLine("==========================================================================================")
            reportSb.appendLine("Geprüfte Konzerte (BAND): $concertCount (Erwartet 56)")
            reportSb.appendLine("Geprüfte Autogrammstunden (SIGNING): $signingCount (Erwartet 40)")
            reportSb.appendLine("Gesamtzahl Veranstaltungszeilen: ${eventLines.size} (Erwartet 96)")
            reportSb.appendLine("Gesamtzahl Künstlerzeilen: ${bandLines.size} (Erwartet 58)")
            reportSb.appendLine("Status: ${if (mismatches.isEmpty()) "100% PARITY SUCCESS" else "PARITY MISMATCH DETECTED (${mismatches.size} Fehler)"}")
            reportSb.appendLine("------------------------------------------------------------------------------------------")
            reportSb.appendLine("--- EVENT-VERGLEICH (96 Zeilen) ---")
            eventLines.forEach { reportSb.appendLine(it) }
            reportSb.appendLine("------------------------------------------------------------------------------------------")
            reportSb.appendLine("--- KÜNSTLER-VERGLEICH (58 Zeilen) ---")
            bandLines.forEach { reportSb.appendLine(it) }
            reportSb.appendLine("==========================================================================================")

            val reportText = reportSb.toString()
            try {
                val docsDir = java.io.File("docs").apply { mkdirs() }
                java.io.File(docsDir, reportFileName).writeText(reportText, Charsets.UTF_8)
            } catch (e: Exception) {
                throw RuntimeException("Fehler beim Schreiben des Berichts '$reportFileName'", e)
            }

            return ParityReport(
                isParity100Percent = mismatches.isEmpty(),
                concertCount = concertCount,
                signingCount = signingCount,
                totalEventsCount = events.size,
                totalBandsCount = bands.size,
                eventLines = eventLines,
                bandLines = bandLines,
                mismatches = mismatches,
                reportText = reportText
            )
        }
    }
}

package com.rhz2026bandplaner.data

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.security.MessageDigest

sealed class PackageValidationResult {
    data class Success(
        val manifest: FestivalManifest,
        val bands: List<Band>,
        val yearDataList: List<Pair<FestivalYearData, List<FestivalEvent>>>,
        val themes: List<ThemePreset>,
        val changeLog: List<ChangeLogEntry>,
        val registry: CentralIdRegistry,
        val warnings: List<String> = emptyList(),
    ) : PackageValidationResult()

    data class Error(
        val errors: List<String>,
        val warnings: List<String> = emptyList(),
    ) : PackageValidationResult()
}

/**
 * Verbindlicher strikter Validator für vollständige Festival-Datenpakete.
 *
 * Verbindliche Paketstruktur:
 * - 'manifest.json': Das zentrale Paket-Manifest mit Schema-Version, latestYear und Jahreseinträgen.
 * - 'bands.json': Katalog aller zeitlosen Künstlerstammdaten.
 * - 'themes.json': Farb-Presets und Jahres-Designs.
 * - 'id_registry.json': Zentrales versioniertes ID-Register (`CentralIdRegistry`).
 * - 'changelog.json' (optional): Protokollierte Datenänderungen.
 * - 'json/festival_YYYY.json': Spezifische Festivaljahresdaten mit Running Order.
 *
 * Schutz- und Integritätsmechanismen:
 * - Verpflichtende SHA-256-Prüfsummen für alle Paketdateien (Manifest-Prüfsumme von extern bereitgestellt, Paketdateien in expectedPackageChecksums).
 * - Strikte UTF-8-Dekodierung ohne stillschweigende Ersatzzeichen (CharacterCodingException bei ungültigen Sequenzen).
 * - Maximale Dateigröße: 10 MB pro Datei; Maximale Paketgröße: 50 MB; Maximale Dateianzahl: 100 Dateien.
 * - Exakte Pfadübereinstimmung ohne relative Fallbacks oder Path-Traversal (`..`).
 * - Keine symbolischen Links oder verzeichnisexternen Dateien.
 *
 * Hinweis zur Authentizität:
 * Ein SHA-256-Hash beweist ausschließlich die technische Datei-Integrität (Schutz vor Übertragungs- und Speicherfehlern),
 * nicht die kryptografische Vertrauenswürdigkeit oder Identität eines Herausgebers.
 */
object FestivalDataPackageValidator {

    const val MAX_FILE_SIZE_BYTES: Long = 10 * 1024 * 1024L // 10 Megabyte Limit pro Datei
    const val MAX_TOTAL_PACKAGE_SIZE_BYTES: Long = 50 * 1024 * 1024L // 50 Megabyte Gesamtlimit
    const val MAX_PACKAGE_FILE_COUNT: Int = 100 // Max 100 Dateien pro Paket

    fun computeSha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(bytes)
        val sb = StringBuilder()
        for (b in hash) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    private fun isValidHex64(hex: String): Boolean {
        if (hex.length != 64) return false
        return hex.all { c -> c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F' }
    }

    private fun decodeStrictUtf8(bytes: ByteArray, fileName: String): String {
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: CharacterCodingException) {
            throw IllegalArgumentException("Datei '$fileName' enthält ungültige UTF-8-Sequenzen: ${e.message}", e)
        }
    }

    fun validatePackageDirectory(
        packageDir: File,
        expectedManifestSha256: String,
        expectedPackageChecksums: Map<String, String>,
    ): PackageValidationResult {
        if (!packageDir.exists() || !packageDir.isDirectory) {
            return PackageValidationResult.Error(listOf("Datenpaket-Verzeichnis '${packageDir.absolutePath}' existiert nicht oder ist kein Ordner."))
        }

        val fileMap = mutableMapOf<String, ByteArray>()
        val readErrors = mutableListOf<String>()

        packageDir.walkTopDown().forEach { file ->
            if (file.isFile) {
                if (Files.isSymbolicLink(file.toPath())) {
                    readErrors.add("Symbolischer Link '${file.name}' im Datenpaket ist unzulässig.")
                    return@forEach
                }

                val relPath = packageDir.toPath().relativize(file.toPath()).toString().replace('\\', '/')
                if (file.length() > MAX_FILE_SIZE_BYTES) {
                    readErrors.add("Datei '$relPath' überschreitet die maximale Größenbegrenzung von 10 MB (${file.length()} Bytes).")
                } else {
                    try {
                        fileMap[relPath] = file.readBytes()
                    } catch (e: Exception) {
                        readErrors.add("Datei '$relPath' konnte nicht gelesen werden: ${e.message}")
                    }
                }
            }
        }

        if (readErrors.isNotEmpty()) {
            return PackageValidationResult.Error(readErrors)
        }

        return validatePackageFiles(fileMap, expectedManifestSha256, expectedPackageChecksums)
    }

    fun validatePackageFiles(
        fileMap: Map<String, ByteArray>,
        expectedManifestSha256: String,
        expectedPackageChecksums: Map<String, String>,
    ): PackageValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        // 1. Paketgrenzen & Pfadsicherheitsprüfungen
        if (fileMap.size > MAX_PACKAGE_FILE_COUNT) {
            errors.add("Die Dateianzahl im Paket (${fileMap.size}) überschreitet das Maximum von $MAX_PACKAGE_FILE_COUNT.")
        }

        val totalPackageSize = fileMap.values.sumOf { it.size.toLong() }
        if (totalPackageSize > MAX_TOTAL_PACKAGE_SIZE_BYTES) {
            errors.add("Die Gesamtgröße des Datenpakets ($totalPackageSize Bytes) überschreitet das Limit von $MAX_TOTAL_PACKAGE_SIZE_BYTES Bytes.")
        }

        for ((path, bytes) in fileMap) {
            if (bytes.size > MAX_FILE_SIZE_BYTES) {
                errors.add("Datei '$path' überschreitet das Größeneinzellimit von 10 MB (${bytes.size} Bytes).")
            }
            if (path.contains("..") || path.startsWith("/") || path.startsWith("\\") || path.contains(":") || path.contains("\\")) {
                errors.add("Unzulässiger oder mehrdeutiger Dateipfad im Datenpaket: '$path'")
            }
        }

        // 2. Verpflichtende Manifest-Prüfsumme verifizieren
        val manifestBytes = fileMap["manifest.json"]
        if (manifestBytes == null) {
            errors.add("Fehlende Pflichtdatei im Datenpaket: 'manifest.json'")
        } else {
            if (expectedManifestSha256.isBlank() || !isValidHex64(expectedManifestSha256)) {
                errors.add("Ungültiges Hex-Format der erwarteten Manifest-Prüfsumme: '$expectedManifestSha256'")
            } else {
                val actualManifestSha = computeSha256(manifestBytes)
                if (!actualManifestSha.equals(expectedManifestSha256, ignoreCase = true)) {
                    errors.add("Abweichende SHA-256-Prüfsumme für 'manifest.json': Erwartet '$expectedManifestSha256', berechnet '$actualManifestSha'")
                }
            }
        }

        // 3. Verpflichtende Prüfsummen für gemeinsame Paketdateien verifizieren
        val requiredFiles = listOf("bands.json", "themes.json", "id_registry.json")
        for (reqFile in requiredFiles) {
            val bytes = fileMap[reqFile]
            if (bytes == null) {
                errors.add("Fehlende Pflichtdatei im Datenpaket: '$reqFile'")
            } else {
                val expectedHash = expectedPackageChecksums[reqFile]
                if (expectedHash.isNullOrBlank() || !isValidHex64(expectedHash)) {
                    errors.add("Fehlende oder ungültige verpflichtende Paket-Prüfsumme für '$reqFile' in expectedPackageChecksums.")
                } else {
                    val actualHash = computeSha256(bytes)
                    if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                        errors.add("Abweichende SHA-256-Prüfsumme für '$reqFile': Erwartet '$expectedHash', berechnet '$actualHash'")
                    }
                }
            }
        }

        val changelogBytes = fileMap["changelog.json"]
        if (changelogBytes != null) {
            val expectedHash = expectedPackageChecksums["changelog.json"]
            if (expectedHash.isNullOrBlank() || !isValidHex64(expectedHash)) {
                errors.add("Fehlende oder ungültige Paket-Prüfsumme für 'changelog.json' in expectedPackageChecksums.")
            } else {
                val actualHash = computeSha256(changelogBytes)
                if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                    errors.add("Abweichende SHA-256-Prüfsumme für 'changelog.json': Erwartet '$expectedHash', berechnet '$actualHash'")
                }
            }
        }

        if (errors.isNotEmpty()) {
            return PackageValidationResult.Error(errors, warnings)
        }

        // 4. Strikte UTF-8-Dekodierung und Schema-Parsing
        val manifestText = try {
            decodeStrictUtf8(manifestBytes!!, "manifest.json")
        } catch (e: Exception) {
            errors.add("Manifest UTF-8-Fehler: ${e.message}")
            ""
        }

        val manifest = if (manifestText.isNotBlank()) {
            try {
                JsonDataParserValidator.parseStrictManifest(manifestText)
            } catch (e: Exception) {
                errors.add("Manifest-Fehler (manifest.json): ${e.message}")
                null
            }
        } else null

        val bandsText = try {
            decodeStrictUtf8(fileMap["bands.json"]!!, "bands.json")
        } catch (e: Exception) {
            errors.add("Bands UTF-8-Fehler: ${e.message}")
            ""
        }
        val bands = if (bandsText.isNotBlank()) {
            try {
                JsonDataParserValidator.parseStrictBands(bandsText)
            } catch (e: Exception) {
                errors.add("Künstlerstammdaten-Fehler (bands.json): ${e.message}")
                emptyList()
            }
        } else emptyList()

        val themesText = try {
            decodeStrictUtf8(fileMap["themes.json"]!!, "themes.json")
        } catch (e: Exception) {
            errors.add("Themes UTF-8-Fehler: ${e.message}")
            ""
        }
        val themes = if (themesText.isNotBlank()) {
            try {
                JsonDataParserValidator.parseStrictThemes(themesText)
            } catch (e: Exception) {
                errors.add("Theme-Presets-Fehler (themes.json): ${e.message}")
                emptyList()
            }
        } else emptyList()

        val registryText = try {
            decodeStrictUtf8(fileMap["id_registry.json"]!!, "id_registry.json")
        } catch (e: Exception) {
            errors.add("Registry UTF-8-Fehler: ${e.message}")
            ""
        }
        val registry = if (registryText.isNotBlank()) {
            try {
                CentralIdRegistry.fromJsonString(registryText)
            } catch (e: Exception) {
                errors.add("CentralIdRegistry-Fehler (id_registry.json): ${e.message}")
                null
            }
        } else null

        val changeLog = if (changelogBytes != null) {
            val changelogText = try {
                decodeStrictUtf8(changelogBytes, "changelog.json")
            } catch (e: Exception) {
                errors.add("Changelog UTF-8-Fehler: ${e.message}")
                ""
            }
            if (changelogText.isNotBlank()) {
                try {
                    JsonDataParserValidator.parseStrictChangeLog(changelogText)
                } catch (e: Exception) {
                    errors.add("Changelog-Fehler (changelog.json): ${e.message}")
                    emptyList()
                }
            } else emptyList()
        } else emptyList()

        if (manifest == null || registry == null) {
            return PackageValidationResult.Error(errors, warnings)
        }

        // 5. Manifest-Strukturprüfungen
        val yearsList = manifest.years
        val duplicateYears = yearsList.map { it.year }.groupingBy { it }.eachCount().filter { it.value > 1 }
        if (duplicateYears.isNotEmpty()) {
            errors.add("Doppelte Festivaljahre im Manifest gefunden: ${duplicateYears.keys}")
        }

        val duplicateFestIds = yearsList.map { it.festivalId }.groupingBy { it }.eachCount().filter { it.value > 1 }
        if (duplicateFestIds.isNotEmpty()) {
            errors.add("Doppelte Festival-IDs im Manifest gefunden: ${duplicateFestIds.keys}")
        }

        val hasLatestYear = yearsList.any { it.year == manifest.latestYear }
        if (!hasLatestYear) {
            errors.add("Das im Manifest als 'latestYear' deklarierte Jahr (${manifest.latestYear}) ist nicht im 'years'-Array enthalten.")
        }

        val yearDataList = mutableListOf<Pair<FestivalYearData, List<FestivalEvent>>>()
        val allEventsList = mutableListOf<FestivalEvent>()
        val loadedFestivalIds = mutableSetOf<String>()

        // 6. Festivaljahr-Dateien verifizieren
        for (yearEntry in manifest.years) {
            val dataUrl = yearEntry.dataUrl.trim()
            if (dataUrl.isBlank()) {
                errors.add("Leere 'dataUrl' im Manifest für Jahr ${yearEntry.year}.")
                continue
            }

            if (dataUrl.contains("..") || dataUrl.startsWith("/") || dataUrl.startsWith("\\") || dataUrl.contains(":")) {
                errors.add("Unzulässiger Dateipfad 'dataUrl' ($dataUrl) im Manifest.")
                continue
            }

            // Exakte Pfadsuche ohne relative Fallbacks
            val yearFileBytes = fileMap[dataUrl]
            if (yearFileBytes == null) {
                errors.add("Referenzierte Festivaljahresdatei '$dataUrl' für Jahr ${yearEntry.year} fehlt im Datenpaket.")
                continue
            }

            val expectedSha = yearEntry.checksumSha256
            if (expectedSha.isNullOrBlank() || !isValidHex64(expectedSha)) {
                errors.add("Ungültiges Hex-Format der SHA-256-Prüfsumme für '$dataUrl': '$expectedSha'")
            } else {
                val computedSha = computeSha256(yearFileBytes)
                if (!computedSha.equals(expectedSha, ignoreCase = true)) {
                    errors.add("Abweichende SHA-256-Prüfsumme für '$dataUrl': Erwartet '$expectedSha', berechnet '$computedSha'")
                }
            }

            val yearJsonText = try {
                decodeStrictUtf8(yearFileBytes, dataUrl)
            } catch (e: Exception) {
                errors.add("Festivaljahr UTF-8-Fehler in '$dataUrl': ${e.message}")
                ""
            }

            val parsedYearPair = if (yearJsonText.isNotBlank()) {
                try {
                    JsonDataParserValidator.parseStrictFestivalYearData(yearJsonText)
                } catch (e: Exception) {
                    errors.add("Festivaljahresdaten-Fehler in '$dataUrl': ${e.message}")
                    null
                }
            } else null

            if (parsedYearPair != null) {
                val (yearData, events) = parsedYearPair

                if (yearData.festivalId != yearEntry.festivalId) {
                    errors.add("Festival-ID-Miskombination in '$dataUrl': Manifest hat '${yearEntry.festivalId}', Datei hat '${yearData.festivalId}'.")
                }

                if (yearData.year != yearEntry.year) {
                    errors.add("Festivaljahr-Miskombination in '$dataUrl': Manifest hat ${yearEntry.year}, Datei hat ${yearData.year}.")
                }

                if (yearData.dataVersion != yearEntry.dataVersion) {
                    errors.add("Widersprüchliche Datenrevision in '$dataUrl': Manifest hat Revision ${yearEntry.dataVersion}, Datei hat ${yearData.dataVersion}.")
                }

                yearDataList.add(parsedYearPair)
                allEventsList.addAll(events)
                loadedFestivalIds.add(yearData.festivalId)
            }
        }

        // 7. Vollständige Referenzen & Registry-Abgleich (Item 4)
        val regBandsMap = registry.getAllBands().associateBy { it.bandId }
        val regEventsMap = registry.getAllEvents().associateBy { it.eventId }

        // A. Registry-Zuordnung sämtlicher globaler Künstlerstammdaten (bands.json)
        for (band in bands) {
            val regBand = regBandsMap[band.bandId]
            if (regBand == null) {
                errors.add("Band '${band.bandId}' in bands.json ist nicht im CentralIdRegistry registriert.")
            } else {
                if (band.musicBrainzId != null && regBand.musicBrainzId != null && band.musicBrainzId != regBand.musicBrainzId) {
                    errors.add("Künstleridentität für Band '${band.bandId}' in bands.json weicht vom CentralIdRegistry ab (MusicBrainz-ID: '${band.musicBrainzId}' vs '${regBand.musicBrainzId}').")
                }
                if (band.spotifyId != null && regBand.spotifyId != null && band.spotifyId != regBand.spotifyId) {
                    errors.add("Künstleridentität für Band '${band.bandId}' in bands.json weicht vom CentralIdRegistry ab (Spotify-ID: '${band.spotifyId}' vs '${regBand.spotifyId}').")
                }
                if (band.wikidataId != null && regBand.wikidataId != null && band.wikidataId != regBand.wikidataId) {
                    errors.add("Künstleridentität für Band '${band.bandId}' in bands.json weicht vom CentralIdRegistry ab (Wikidata-ID: '${band.wikidataId}' vs '${regBand.wikidataId}').")
                }
            }
        }

        // B. Theme-Jahresreferenzen prüfen
        for (theme in themes) {
            if (theme.festivalYearRef != null) {
                val yearExists = manifest.years.any { it.year == theme.festivalYearRef }
                if (!yearExists) {
                    errors.add("Theme '${theme.themeId}' verweist auf Festivaljahr ${theme.festivalYearRef}, das nicht im Manifest enthalten ist.")
                }
            }
        }

        // C. Validierung der einzelnen Festivaljahre im strictMode
        for ((yData, events) in yearDataList) {
            val valRes = FestivalDataValidator.validate(
                yearData = yData,
                bands = bands,
                events = events,
                themePresets = themes,
                strictMode = true,
                registry = registry
            )

            when (valRes) {
                is ValidationResult.Error -> {
                    errors.addAll(valRes.errors.map { "[Festival ${yData.year}] $it" })
                    warnings.addAll(valRes.warnings.map { "[Festival ${yData.year}] $it" })
                }
                is ValidationResult.Success -> {
                    warnings.addAll(valRes.warnings.map { "[Festival ${yData.year}] $it" })
                }
            }
        }

        // D. Changelog Prüfungen
        val changeIdCounts = changeLog.map { it.changeId }.groupingBy { it }.eachCount()
        changeIdCounts.filter { it.value > 1 }.forEach { (id, count) ->
            errors.add("Doppelte Change-ID im Changelog: '$id' ($count Mal)")
        }

        for (entry in changeLog) {
            val manifestYear = manifest.years.find { it.festivalId == entry.festivalId }
            if (manifestYear == null) {
                errors.add("Changelog-Eintrag '${entry.changeId}' verweist auf unbekanntes Festival '${entry.festivalId}'.")
            } else if (entry.dataVersion > manifestYear.dataVersion) {
                errors.add("Changelog-Eintrag '${entry.changeId}' hat Datenrevision ${entry.dataVersion}, die höher ist als die Festivaljahr-Revision ${manifestYear.dataVersion}.")
            }

            if (entry.bandId != null && entry.bandId.isNotBlank()) {
                val bandExists = bands.any { it.bandId == entry.bandId } || regBandsMap.containsKey(entry.bandId)
                if (!bandExists) {
                    errors.add("Changelog-Eintrag '${entry.changeId}' verweist auf nicht existierende Band '${entry.bandId}'.")
                }
            }

            val targetEvent = allEventsList.find { it.eventId == entry.eventId } ?: regEventsMap[entry.eventId]?.let { regEvt ->
                FestivalEvent(
                    eventId = regEvt.eventId,
                    bandId = regEvt.bandId,
                    festivalId = regEvt.festivalId,
                    type = regEvt.type,
                    dayDate = null,
                    startTime = null,
                    endTime = null,
                    stage = null,
                    status = EventStatus.SCHEDULED
                )
            }

            if (entry.eventId != null && entry.eventId.isNotBlank()) {
                if (targetEvent == null) {
                    errors.add("Changelog-Eintrag '${entry.changeId}' verweist auf nicht existierendes Event '${entry.eventId}'.")
                } else if (targetEvent.festivalId != entry.festivalId) {
                    errors.add("Changelog-Eintrag '${entry.changeId}' verweist auf Event '${entry.eventId}' (${targetEvent.festivalId}), das nicht zum angegebenen Festival '${entry.festivalId}' gehört.")
                }
            }

            if (entry.bandId != null && entry.bandId.isNotBlank() && entry.eventId != null && entry.eventId.isNotBlank()) {
                if (targetEvent != null && targetEvent.bandId != entry.bandId) {
                    errors.add("Changelog-Eintrag '${entry.changeId}': Event '${entry.eventId}' gehört zu Band '${targetEvent.bandId}', im Changelog ist jedoch Band '${entry.bandId}' angegeben.")
                }
            }
        }

        return if (errors.isNotEmpty()) {
            PackageValidationResult.Error(errors = errors, warnings = warnings)
        } else {
            PackageValidationResult.Success(
                manifest = manifest,
                bands = bands,
                yearDataList = yearDataList,
                themes = themes,
                changeLog = changeLog,
                registry = registry,
                warnings = warnings
            )
        }
    }
}

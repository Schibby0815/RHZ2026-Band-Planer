package com.rhz2026bandplaner.data

import java.io.File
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
 * Eigenständige produktive Komponente zur vollumfänglichen Prüfung von Festival-Datenpaketen.
 *
 * Führt die Integritäts- und Integritätsprüfung aller JSON-Dateien eines Datenpakets durch,
 * ohne Daten in den laufenden App-Speicher zu übernehmen oder Zustand zu verändern (All-or-Nothing).
 *
 * Hinweis zur Authentizität:
 * Ein SHA-256-Hash beweist ausschließlich die technische Datei-Integrität (Schutz vor Übertragungsfehlern),
 * nicht die krypto-grafische Vertrauenswürdigkeit oder Herkunft eines Herausgebers.
 */
object FestivalDataPackageValidator {

    private const val MAX_FILE_SIZE_BYTES: Long = 10 * 1024 * 1024L // 10 Megabyte Limit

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

    fun validatePackageDirectory(
        packageDir: File,
        expectedChecksums: Map<String, String> = emptyMap(),
    ): PackageValidationResult {
        if (!packageDir.exists() || !packageDir.isDirectory) {
            return PackageValidationResult.Error(listOf("Datenpaket-Verzeichnis '${packageDir.absolutePath}' existiert nicht oder ist kein Ordner."))
        }

        val fileMap = mutableMapOf<String, ByteArray>()
        val readErrors = mutableListOf<String>()

        packageDir.walkTopDown().forEach { file ->
            if (file.isFile) {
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

        return validatePackageFiles(fileMap, expectedChecksums)
    }

    fun validatePackageFiles(
        fileMap: Map<String, ByteArray>,
        expectedChecksums: Map<String, String> = emptyMap(),
    ): PackageValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        // 1. Unzulässige Dateipfade prüfen
        for (path in fileMap.keys) {
            if (path.contains("..") || path.startsWith("/") || path.startsWith("\\") || path.contains(":")) {
                errors.add("Unzulässiger oder mehrdeutiger Dateipfad im Datenpaket: '$path'")
            }
        }

        // 2. Erforderliche Dateien auf Vorhandensein prüfen
        val manifestBytes = fileMap["manifest.json"]
        if (manifestBytes == null) {
            errors.add("Fehlende Pflichtdatei im Datenpaket: 'manifest.json'")
        }

        val bandsBytes = fileMap["bands.json"]
        if (bandsBytes == null) {
            errors.add("Fehlende Pflichtdatei im Datenpaket: 'bands.json'")
        }

        val themesBytes = fileMap["themes.json"]
        if (themesBytes == null) {
            errors.add("Fehlende Pflichtdatei im Datenpaket: 'themes.json'")
        }

        val registryBytes = fileMap["id_registry.json"]
        if (registryBytes == null) {
            errors.add("Fehlende Pflichtdatei im Datenpaket: 'id_registry.json'")
        }

        if (errors.isNotEmpty()) {
            return PackageValidationResult.Error(errors, warnings)
        }

        // 3. Optionaler Prüfsummenvergleich für mitgelieferte Paketdateien
        for ((relPath, expectedHash) in expectedChecksums) {
            val bytes = fileMap[relPath]
            if (bytes == null) {
                errors.add("Erwartete Paketdatei '$relPath' fehlt für den Prüfsummenvergleich.")
            } else {
                if (!isValidHex64(expectedHash)) {
                    errors.add("Ungültiges Hex-Format der erwarteten SHA-256-Prüfsumme für '$relPath': '$expectedHash'")
                } else {
                    val actualHash = computeSha256(bytes)
                    if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                        errors.add("Abweichende SHA-256-Prüfsumme für '$relPath': Erwartet '$expectedHash', berechnet '$actualHash'")
                    }
                }
            }
        }

        // 4. Manifest strikt parsen und validieren
        val manifestText = manifestBytes!!.toString(Charsets.UTF_8)
        val manifest = try {
            JsonDataParserValidator.parseStrictManifest(manifestText)
        } catch (e: Exception) {
            errors.add("Manifest-Fehler (manifest.json): ${e.message}")
            null
        }

        // 5. Bands strikt parsen
        val bandsText = bandsBytes!!.toString(Charsets.UTF_8)
        val bands = try {
            JsonDataParserValidator.parseStrictBands(bandsText)
        } catch (e: Exception) {
            errors.add("Künstlerstammdaten-Fehler (bands.json): ${e.message}")
            emptyList()
        }

        // 6. Themes strikt parsen
        val themesText = themesBytes!!.toString(Charsets.UTF_8)
        val themes = try {
            JsonDataParserValidator.parseStrictThemes(themesText)
        } catch (e: Exception) {
            errors.add("Theme-Presets-Fehler (themes.json): ${e.message}")
            emptyList()
        }

        // 7. CentralIdRegistry strikt parsen
        val registryText = registryBytes!!.toString(Charsets.UTF_8)
        val registry = try {
            CentralIdRegistry.fromJsonString(registryText)
        } catch (e: Exception) {
            errors.add("CentralIdRegistry-Fehler (id_registry.json): ${e.message}")
            null
        }

        // 8. Changelog (falls vorhanden) strikt parsen
        val changelogBytes = fileMap["changelog.json"] ?: fileMap["json/changelog.json"]
        val changeLog = if (changelogBytes != null) {
            try {
                JsonDataParserValidator.parseStrictChangeLog(changelogBytes.toString(Charsets.UTF_8))
            } catch (e: Exception) {
                errors.add("Changelog-Fehler (changelog.json): ${e.message}")
                emptyList()
            }
        } else {
            emptyList()
        }

        if (manifest == null) {
            return PackageValidationResult.Error(errors, warnings)
        }

        // Manifest Strukturprüfungen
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

        // 9. Festivaljahr-Dateien prüfen & SHA-256 verifizieren
        for (yearEntry in manifest.years) {
            val dataUrl = yearEntry.dataUrl.trim()
            if (dataUrl.isBlank()) {
                errors.add("Leere 'dataUrl' im Manifest für Jahr ${yearEntry.year}.")
                continue
            }

            if (dataUrl.contains("..") || dataUrl.startsWith("/") || dataUrl.contains(":")) {
                errors.add("Unzulässiger Dateipfad 'dataUrl' ($dataUrl) im Manifest.")
                continue
            }

            val yearFileBytes = fileMap[dataUrl] ?: fileMap[dataUrl.removePrefix("json/")]
            if (yearFileBytes == null) {
                errors.add("Referenzierte Festivaljahresdatei '$dataUrl' für Jahr ${yearEntry.year} fehlt im Datenpaket.")
                continue
            }

            val expectedSha = yearEntry.checksumSha256
            if (expectedSha.isNullOrBlank()) {
                errors.add("Fehlende SHA-256-Prüfsumme im Manifest für Datei '$dataUrl'.")
            } else if (!isValidHex64(expectedSha)) {
                errors.add("Ungültiges Hex-Format der SHA-256-Prüfsumme für '$dataUrl': '$expectedSha'")
            } else {
                val computedSha = computeSha256(yearFileBytes)
                if (!computedSha.equals(expectedSha, ignoreCase = true)) {
                    errors.add("Abweichende SHA-256-Prüfsumme für '$dataUrl': Erwartet '$expectedSha', berechnet '$computedSha'")
                }
            }

            val yearJsonText = yearFileBytes.toString(Charsets.UTF_8)
            val parsedYearPair = try {
                JsonDataParserValidator.parseStrictFestivalYearData(yearJsonText)
            } catch (e: Exception) {
                errors.add("Festivaljahresdaten-Fehler in '$dataUrl': ${e.message}")
                null
            }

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

        // 10. Gesamtheitliche Kollisions- & Referenzprüfungen
        val bandIdCounts = bands.map { it.bandId }.groupingBy { it }.eachCount()
        bandIdCounts.filter { it.value > 1 }.forEach { (id, count) ->
            errors.add("Doppelte Band-ID im Paket-Gesamtbestand: '$id' ($count Mal)")
        }

        val eventIdCounts = allEventsList.map { it.eventId }.groupingBy { it }.eachCount()
        eventIdCounts.filter { it.value > 1 }.forEach { (id, count) ->
            errors.add("Doppelte Event-ID im Paket-Gesamtbestand: '$id' ($count Mal)")
        }

        val themeIdCounts = themes.map { it.themeId }.groupingBy { it }.eachCount()
        themeIdCounts.filter { it.value > 1 }.forEach { (id, count) ->
            errors.add("Doppelte Theme-ID im Paket-Gesamtbestand: '$id' ($count Mal)")
        }

        // Validierung jedes Festivaljahres im strictMode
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

        // Changelog Referenzen prüfen
        val validBandIds = bands.map { it.bandId }.toSet()
        val validEventIds = allEventsList.map { it.eventId }.toSet()
        val regBandIds = registry?.getAllBands()?.map { it.bandId }?.toSet() ?: emptySet()
        val regEventIds = registry?.getAllEvents()?.map { it.eventId }?.toSet() ?: emptySet()

        val changeIdCounts = changeLog.map { it.changeId }.groupingBy { it }.eachCount()
        changeIdCounts.filter { it.value > 1 }.forEach { (id, count) ->
            errors.add("Doppelte Change-ID im Changelog: '$id' ($count Mal)")
        }

        for (entry in changeLog) {
            if (!loadedFestivalIds.contains(entry.festivalId) && entry.festivalId != "rhz-2026") {
                errors.add("Changelog-Eintrag '${entry.changeId}' verweist auf unbekanntes Festival '${entry.festivalId}'.")
            }

            if (entry.bandId != null && entry.bandId.isNotBlank()) {
                if (!validBandIds.contains(entry.bandId) && !regBandIds.contains(entry.bandId)) {
                    errors.add("Changelog-Eintrag '${entry.changeId}' verweist auf nicht existierende Band '${entry.bandId}'.")
                }
            }

            if (entry.eventId != null && entry.eventId.isNotBlank()) {
                if (!validEventIds.contains(entry.eventId) && !regEventIds.contains(entry.eventId)) {
                    errors.add("Changelog-Eintrag '${entry.changeId}' verweist auf nicht existierendes Event '${entry.eventId}'.")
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
                registry = registry!!,
                warnings = warnings
            )
        }
    }
}

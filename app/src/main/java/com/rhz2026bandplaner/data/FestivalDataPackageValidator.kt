package com.rhz2026bandplaner.data

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.nio.file.LinkOption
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
        val approvedImagesMap: Map<String, List<BandImage>> = emptyMap(),
        val unapprovedImagesMap: Map<String, List<BandImage>> = emptyMap(),
        val invalidImagesMap: Map<String, List<BandImage>> = emptyMap(),
        val revokedImagesMap: Map<String, List<BandImage>> = emptyMap(),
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
 * - Leere oder ausschließlich aus Leerzeichen bestehende JSON-Dateien werden strikt abgelehnt.
 * - Maximale Dateigröße: 10 MB pro Datei (2 MB je Bilddatei); Maximale Paketgröße: 100 MB;
 *   Getrennte feste Dateianzahlgrenzen: max. 50 Kern-/JSON-Dateien + max. 500 Medien-Dateien unter `band_images/`, gesamt max. 550 Dateien.
 * - Exakte Pfadübereinstimmung ohne relative Fallbacks oder Path-Traversal (`..`).
 * - Keine symbolischen Links oder verzeichnisexternen Dateien.
 * - Medienisolierung: Ungültige/ungeklärte Bilder werden im Erfolgsfall isoliert bereitgestellt, ohne das Gesamtpaket abzubrechen.
 *
 * Hinweis zur Authentizität:
 * Ein SHA-256-Hash beweist ausschließlich die technische Datei-Integrität (Schutz vor Übertragungs- und Speicherfehlern),
 * nicht die kryptografische Vertrauenswürdigkeit oder Identität eines Herausgebers.
 */
object FestivalDataPackageValidator {

    const val MAX_FILE_SIZE_BYTES: Long = 10 * 1024 * 1024L // 10 Megabyte Limit pro Datei
    const val MAX_TOTAL_PACKAGE_SIZE_BYTES: Long = 100 * 1024 * 1024L // 100 Megabyte Gesamtlimit (skaliert für 167–500 Bandfotos + Jahresdaten)
    const val MAX_CORE_PACKAGE_FILE_COUNT: Int = 50 // Max 50 Nicht-Medien-/JSON-Dateien pro Paket
    const val MAX_MEDIA_FILES_PER_PACKAGE: Int = 500 // Max 500 geprüfte Bilddateien (`band_images/*`) pro Paket
    const val MAX_PACKAGE_FILE_COUNT: Int = MAX_CORE_PACKAGE_FILE_COUNT + MAX_MEDIA_FILES_PER_PACKAGE // Max 550 Dateien gesamt pro Paket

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
        if (bytes.isEmpty()) {
            throw IllegalArgumentException("Datei '$fileName' ist leer.")
        }
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val text = try {
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: CharacterCodingException) {
            throw IllegalArgumentException("Datei '$fileName' enthält ungültige UTF-8-Sequenzen: ${e.message}", e)
        }
        if (text.isBlank()) {
            throw IllegalArgumentException("Datei '$fileName' ist leer oder enthält nur Leerzeichen.")
        }
        return text
    }

    fun validatePackageDirectory(
        packageDir: File,
        expectedManifestSha256: String,
        expectedPackageChecksums: Map<String, String>,
    ): PackageValidationResult {
        if (!packageDir.exists() || !packageDir.isDirectory) {
            return PackageValidationResult.Error(listOf("Datenpaket-Verzeichnis '${packageDir.absolutePath}' existiert nicht oder ist kein Ordner."))
        }

        if (Files.isSymbolicLink(packageDir.toPath()) || !Files.isDirectory(packageDir.toPath(), LinkOption.NOFOLLOW_LINKS)) {
            return PackageValidationResult.Error(listOf("Das Paketwurzelverzeichnis ist ein unzulässiger symbolischer Link oder kein regulärer Ordner."))
        }

        val canonicalBasePath = packageDir.canonicalFile.toPath()
        val normalizedBasePath = packageDir.toPath().normalize()
        val fileMap = mutableMapOf<String, ByteArray>()
        val readErrors = mutableListOf<String>()

        var totalSize = 0L
        var fileCount = 0
        var coreFileCount = 0
        var mediaFileCount = 0
        var limitExceeded = false

        val iterator = packageDir.walkTopDown().onEnter { dir ->
            if (Files.isSymbolicLink(dir.toPath()) || !Files.isDirectory(dir.toPath(), LinkOption.NOFOLLOW_LINKS)) {
                readErrors.add("Symbolischer Verzeichnislink '${dir.name}' im Datenpaket ist unzulässig.")
                false // Enter abgelehnt
            } else {
                true
            }
        }.iterator()

        while (iterator.hasNext()) {
            if (limitExceeded) break
            val file = iterator.next()

            if (file.isFile) {
                val filePath = file.toPath()
                if (Files.isSymbolicLink(filePath)) {
                    readErrors.add("Symbolischer Dateilink '${file.name}' im Datenpaket ist unzulässig.")
                    continue
                }

                if (!Files.isRegularFile(filePath, LinkOption.NOFOLLOW_LINKS)) {
                    readErrors.add("Nicht-reguläre Datei '${file.name}' im Datenpaket ist unzulässig.")
                    continue
                }

                val canonicalFilePath = file.canonicalFile.toPath()
                val normalizedFilePath = filePath.normalize()
                if (!canonicalFilePath.startsWith(canonicalBasePath) || !normalizedFilePath.startsWith(normalizedBasePath)) {
                    readErrors.add("Datei '${file.name}' liegt außerhalb des Datenpaket-Verzeichnisses.")
                    continue
                }

                val relPath = packageDir.toPath().relativize(filePath).toString().replace('\\', '/')
                fileCount++
                if (MediaValidator.isAllowedBinaryMediaPath(relPath)) {
                    mediaFileCount++
                    if (mediaFileCount > MAX_MEDIA_FILES_PER_PACKAGE) {
                        readErrors.add("Die Medien-Dateianzahl im Paket ($mediaFileCount) überschreitet das Maximum von $MAX_MEDIA_FILES_PER_PACKAGE.")
                        limitExceeded = true
                        break
                    }
                } else {
                    coreFileCount++
                    if (coreFileCount > MAX_CORE_PACKAGE_FILE_COUNT) {
                        readErrors.add("Die Kern-Dateianzahl im Paket ($coreFileCount) überschreitet das Maximum von $MAX_CORE_PACKAGE_FILE_COUNT.")
                        limitExceeded = true
                        break
                    }
                }
                if (fileCount > MAX_PACKAGE_FILE_COUNT) {
                    readErrors.add("Die Dateianzahl im Paket ($fileCount) überschreitet das Maximum von $MAX_PACKAGE_FILE_COUNT.")
                    limitExceeded = true
                    break
                }

                val outStream = java.io.ByteArrayOutputStream()
                var currentFileBytesRead = 0L

                try {
                    file.inputStream().use { input ->
                        val buffer = ByteArray(8192)
                        var bytesRead: Int
                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            currentFileBytesRead += bytesRead
                            if (currentFileBytesRead > MAX_FILE_SIZE_BYTES) {
                                readErrors.add("Datei '$relPath' überschreitet die maximale Einzeldateigröße von 10 MB ($currentFileBytesRead Bytes).")
                                limitExceeded = true
                                break
                            }
                            totalSize += bytesRead
                            if (totalSize > MAX_TOTAL_PACKAGE_SIZE_BYTES) {
                                val maxMb = MAX_TOTAL_PACKAGE_SIZE_BYTES / (1024L * 1024L)
                                readErrors.add("Die Gesamtgröße des Datenpakets ($totalSize Bytes) überschreitet das Limit von $maxMb MB.")
                                limitExceeded = true
                                break
                            }
                            outStream.write(buffer, 0, bytesRead)
                        }
                    }
                    if (!limitExceeded) {
                        val bytes = outStream.toByteArray()
                        if (bytes.isEmpty()) {
                            readErrors.add("Datei '$relPath' ist leer.")
                        } else {
                            fileMap[relPath] = bytes
                        }
                    }
                } catch (e: Exception) {
                    readErrors.add("Datei '$relPath' konnte nicht gelesen werden: ${e.message}")
                }
            }
        }

        if (limitExceeded || readErrors.isNotEmpty()) {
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

        // 1. Paketgrenzen & Pfadsicherheitsprüfungen (getrennte feste Kern- & Mediengrenzen)
        val mediaFileCount = fileMap.keys.count { MediaValidator.isAllowedBinaryMediaPath(it) }
        val coreFileCount = fileMap.size - mediaFileCount
        if (coreFileCount > MAX_CORE_PACKAGE_FILE_COUNT) {
            errors.add("Die Kern-Dateianzahl im Paket ($coreFileCount) überschreitet das Maximum von $MAX_CORE_PACKAGE_FILE_COUNT.")
        }
        if (mediaFileCount > MAX_MEDIA_FILES_PER_PACKAGE) {
            errors.add("Die Medien-Dateianzahl im Paket ($mediaFileCount) überschreitet das Maximum von $MAX_MEDIA_FILES_PER_PACKAGE.")
        }
        if (fileMap.size > MAX_PACKAGE_FILE_COUNT) {
            errors.add("Die Dateianzahl im Paket (${fileMap.size}) überschreitet das Maximum von $MAX_PACKAGE_FILE_COUNT.")
        }

        val totalPackageSize = fileMap.values.sumOf { it.size.toLong() }
        if (totalPackageSize > MAX_TOTAL_PACKAGE_SIZE_BYTES) {
            errors.add("Die Gesamtgröße des Datenpakets ($totalPackageSize Bytes) überschreitet das Limit von $MAX_TOTAL_PACKAGE_SIZE_BYTES Bytes.")
        }

        for ((path, bytes) in fileMap) {
            if (bytes.isEmpty()) {
                errors.add("Datei '$path' ist leer oder enthält nur Leerzeichen.")
            }
            if (bytes.size > MAX_FILE_SIZE_BYTES) {
                errors.add("Datei '$path' überschreitet das Größeneinzellimit von 10 MB (${bytes.size} Bytes).")
            }
            if (path.contains("..") || path.startsWith("/") || path.startsWith("\\") || path.contains(":") || path.contains("\\")) {
                errors.add("Unzulässiger oder mehrdeutiger Dateipfad im Datenpaket: '$path'")
            }
            if (MediaValidator.isAllowedBinaryMediaPath(path)) {
                if (bytes.size > ImageCacheManager.MAX_SINGLE_FILE_BYTES) {
                    errors.add("Bilddatei '$path' überschreitet das Medien-Einzeldateilimit von 2 MB (${bytes.size} Bytes).")
                }
                if (!MediaValidator.isValidImageMagicBytes(bytes, path)) {
                    errors.add("Bilddatei '$path' enthält ungültige Bild-Header (Magic Bytes).")
                }
                val expectedHash = expectedPackageChecksums[path]
                if (expectedHash.isNullOrBlank() || !isValidHex64(expectedHash)) {
                    errors.add("Fehlende oder ungültige verpflichtende Paket-Prüfsumme für Bilddatei '$path' in expectedPackageChecksums.")
                } else {
                    val actualHash = computeSha256(bytes)
                    if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                        errors.add("Abweichende SHA-256-Prüfsumme für Bilddatei '$path': Erwartet '$expectedHash', berechnet '$actualHash'")
                    }
                }
            } else {
                try {
                    decodeStrictUtf8(bytes, path)
                } catch (e: Exception) {
                    errors.add("Datei '$path' enthält ungültige UTF-8-Sequenzen: ${e.message}")
                }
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
        val requiredFiles = listOf("bands.json", "themes.json", "id_registry.json", "changelog.json")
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

        // Prüfe ob expectedPackageChecksums Einträge für nicht existierende Dateien enthält
        for (checkPath in expectedPackageChecksums.keys) {
            if (!fileMap.containsKey(checkPath)) {
                errors.add("In expectedPackageChecksums angegebene Datei '$checkPath' existiert nicht im Datenpaket.")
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

        val changelogBytes = fileMap["changelog.json"]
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

        // 5. Manifest-Struktur- & Deklarationsprüfungen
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

        // Prüfe auf undeclarierte Paketdateien (inkl. referenzierter Paket-Bilddateien aus bands.json)
        val allowedFiles = mutableSetOf("manifest.json", "bands.json", "themes.json", "id_registry.json")
        if (changelogBytes != null) allowedFiles.add("changelog.json")
        manifest.years.forEach { allowedFiles.add(it.dataUrl) }
        bands.forEach { b ->
            b.images.forEach { img ->
                val localPath = img.localAssetPath
                if (localPath != null && MediaValidator.isAllowedBinaryMediaPath(localPath)) {
                    allowedFiles.add(localPath)
                }
            }
        }

        val extraFiles = fileMap.keys.filter { it !in allowedFiles }
        if (extraFiles.isNotEmpty()) {
            errors.add("Nicht deklarierte Datei(en) im Datenpaket gefunden: ${extraFiles.joinToString(", ")}")
        }

        val yearDataList = mutableListOf<Pair<FestivalYearData, List<FestivalEvent>>>()
        val allEventsList = mutableListOf<FestivalEvent>()
        val loadedFestivalIds = mutableSetOf<String>()

        // 6. Festivaljahr-Dateien verifizieren
        for (yearEntry in manifest.years) {
            val dataUrl = yearEntry.dataUrl // Keinesfalls trim()!
            if (dataUrl.isBlank()) {
                errors.add("Leere 'dataUrl' im Manifest für Jahr ${yearEntry.year}.")
                continue
            }

            if (dataUrl.contains("..") || dataUrl.startsWith("/") || dataUrl.startsWith("\\") || dataUrl.contains(":")) {
                errors.add("Unzulässiger Dateipfad 'dataUrl' ($dataUrl) im Manifest.")
                continue
            }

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

                // Prüfe auch ob expectedPackageChecksums einen abweichenden Wert für dieselbe Datei deklariert
                val pkgExpectedHash = expectedPackageChecksums[dataUrl]
                if (pkgExpectedHash != null && !pkgExpectedHash.equals(expectedSha, ignoreCase = true)) {
                    errors.add("Widersprüchliche Prüfsummenangaben für '$dataUrl': Manifest deklariert '$expectedSha', expectedPackageChecksums deklariert '$pkgExpectedHash'.")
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

        // 7. Theme- & Medienvalidierung mit Isolierung (Task 2 & 5)
        val themeIssues = ThemeValidator.validateThemes(themes)
        warnings.addAll(themeIssues) // Kontrastwarnungen invalidieren nicht das Paket

        val approvedImagesMap = mutableMapOf<String, List<BandImage>>()
        val unapprovedImagesMap = mutableMapOf<String, List<BandImage>>()
        val invalidImagesMap = mutableMapOf<String, List<BandImage>>()
        val revokedImagesMap = mutableMapOf<String, List<BandImage>>()

        val sanitizedBands = mutableListOf<Band>()

        for (band in bands) {
            val (bMediaErrors, bMediaWarnings) = MediaValidator.validateBandMedia(band)
            if (bMediaErrors.isNotEmpty()) {
                warnings.addAll(bMediaErrors.map { "Logo/Quell-Fehler gesperrt für Band '${band.bandId}': $it" })
            }
            warnings.addAll(bMediaWarnings)

            val mediaDetailed = MediaValidator.validateBandImagesDetailed(
                images = band.images,
                bandId = band.bandId,
                packageFileMap = fileMap,
                promoteVerifiedEntries = true,
            )
            if (mediaDetailed.errors.isNotEmpty()) {
                errors.addAll(mediaDetailed.errors)
            }
            if (mediaDetailed.approvedImages.isNotEmpty()) {
                approvedImagesMap[band.bandId] = mediaDetailed.approvedImages
            }
            if (mediaDetailed.unapprovedImages.isNotEmpty()) {
                unapprovedImagesMap[band.bandId] = mediaDetailed.unapprovedImages
            }
            if (mediaDetailed.invalidImages.isNotEmpty()) {
                invalidImagesMap[band.bandId] = mediaDetailed.invalidImages
            }
            if (mediaDetailed.revokedImages.isNotEmpty()) {
                revokedImagesMap[band.bandId] = mediaDetailed.revokedImages
            }
            warnings.addAll(mediaDetailed.warnings)

            val safeLogoUrl = if (MediaValidator.isSecureUrl(band.logoUrl)) band.logoUrl else null
            val safeSources = band.sources.mapNotNull { src ->
                if (src.sourceId.isBlank() || src.sourceName.isBlank()) return@mapNotNull null
                val safeUrl = if (MediaValidator.isSecureUrl(src.url)) src.url else null
                val safeLicUrl = if (src.license != null && MediaValidator.isSecureUrl(src.license.url)) src.license.url else null
                val safeLic = src.license?.let { lic ->
                    if (lic.licenseName.isBlank()) null else lic.copy(url = safeLicUrl)
                }
                src.copy(url = safeUrl, license = safeLic)
            }
            sanitizedBands.add(
                band.copy(
                    images = mediaDetailed.approvedImages,
                    revokedImages = mediaDetailed.revokedImages,
                    logoUrl = safeLogoUrl,
                    sources = safeSources,
                )
            )
        }

        for ((yData, events) in yearDataList) {
            for (src in yData.sources) {
                val (sErr, sWarn) = MediaValidator.validateDataSourceRef(src, "FestivalJahr ${yData.year}")
                warnings.addAll(sErr)
                warnings.addAll(sWarn)
            }
            for (evt in events) {
                for (src in evt.sources) {
                    val (sErr, sWarn) = MediaValidator.validateDataSourceRef(src, "Event '${evt.eventId}'")
                    warnings.addAll(sErr)
                    warnings.addAll(sWarn)
                }
            }
        }

        // 8. Registrierungs- & Referenzabgleich
        val regBandsMap = registry.getAllBands().associateBy { it.bandId }
        val regEventsMap = registry.getAllEvents().associateBy { it.eventId }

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

                // Vertrauenskette für dynamisch verifizierte Spotify-Links (Phase 09C)
                val spUrl = band.spotifyUrl?.trim()?.takeIf { it.isNotEmpty() }
                val spId = band.spotifyId?.trim()?.takeIf { it.isNotEmpty() }
                if (spUrl != null && !MediaValidator.isSecureUrl(spUrl)) {
                    errors.add("Unsichere spotifyUrl für Band '${band.bandId}': '$spUrl'.")
                }
                if (spId != null && spUrl != null && spUrl.startsWith("https://open.spotify.com/artist/")) {
                    val expectedUrl = "https://open.spotify.com/artist/$spId"
                    if (spUrl != expectedUrl) {
                        errors.add("spotifyUrl '$spUrl' widerspricht spotifyId '$spId' für Band '${band.bandId}'.")
                    }
                }
                val verification = band.spotifyVerification
                if (verification != null) {
                    if (spId == null || spUrl == null) {
                        errors.add("Band '${band.bandId}' besitzt spotifyVerification ohne vollständige spotifyId und spotifyUrl.")
                    } else if (!verification.isValidFor(band.bandId, spId, spUrl)) {
                        errors.add("Ungültige oder widersprüchliche spotifyVerification für Band '${band.bandId}'.")
                    } else {
                        val expectedCanonicalUrl = "https://open.spotify.com/artist/$spId"
                        if (spUrl != expectedCanonicalUrl) {
                            errors.add("Verifizierte spotifyUrl für Band '${band.bandId}' muss '$expectedCanonicalUrl' entsprechen.")
                        }
                        if (regBand.spotifyId != spId) {
                            errors.add("Verifizierte Spotify-ID '$spId' für Band '${band.bandId}' muss im CentralIdRegistry identisch hinterlegt sein (gefunden: '${regBand.spotifyId}').")
                        }
                    }
                }
            }
        }

        for (theme in themes) {
            if (theme.festivalYearRef != null) {
                val yearExists = manifest.years.any { it.year == theme.festivalYearRef }
                if (!yearExists) {
                    errors.add("Theme '${theme.themeId}' verweist auf Festivaljahr ${theme.festivalYearRef}, das nicht im Manifest enthalten ist.")
                }
            }
        }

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

            if (entry.source != null) {
                val (sErr, sWarn) = MediaValidator.validateDataSourceRef(entry.source, "Changelog '${entry.changeId}'")
                warnings.addAll(sErr)
                warnings.addAll(sWarn)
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
                bands = sanitizedBands,
                yearDataList = yearDataList,
                themes = themes,
                changeLog = changeLog,
                registry = registry,
                warnings = warnings,
                approvedImagesMap = approvedImagesMap,
                unapprovedImagesMap = unapprovedImagesMap,
                invalidImagesMap = invalidImagesMap,
                revokedImagesMap = revokedImagesMap
            )
        }
    }
}

package com.rhz2026bandplaner.data

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * Dauerhafte, monoton steigende Sicherheitsgrenze gegen Versionsrückschritte (Rollback/Downgrade)
 * sowie gegen abweichende Paket-Inhalte bei identischer `packageSequence`.
 */
data class PackageSecurityFloor(
    val highestAcceptedSequence: Int = 1,
    val highestAcceptedIndexSha256: String? = null,
    val highestAcceptedFileBindings: Map<String, String> = emptyMap(),
    val highestAcceptedYearVersions: Map<Int, Int> = emptyMap(),
    val highestAcceptedLatestYear: Int? = null,
    val updatedAtUtc: String? = null,
)

sealed class SignedIndexVerificationResult {
    data class Valid(
        val index: SignedPackageIndex,
        val verifiedKey: TrustedSigningKey,
    ) : SignedIndexVerificationResult()

    data class Invalid(
        val errors: List<String>,
    ) : SignedIndexVerificationResult()
}

sealed class VerifiedOnlinePackageResult {
    data class Valid(
        val index: SignedPackageIndex,
        val verifiedKey: TrustedSigningKey,
        val validatedPackage: PackageValidationResult.Success,
        val indexBytes: ByteArray,
        val signatureText: String,
        val fileBytesMap: Map<String, ByteArray>,
    ) : VerifiedOnlinePackageResult()

    data class Invalid(
        val errors: List<String>,
    ) : VerifiedOnlinePackageResult()
}

/**
 * Vollständige kryptografische und fachliche Prüfung signierter Online-Datenpakete.
 *
 * Prüfkette vor jeder lokalen Aktivierung:
 * 1. Strikte UTF-8-Dekodierung und Schema-Validierung von `package_index.json` (inkl. Verbot doppelter JSON-Schlüssel).
 * 2. Kanalprüfung (`production` vs `archive_test`), Schlüssel-Status (`ACTIVE` / `VERIFY_ONLY`, Ablehnung unbekannter & `REVOKED` Schlüssel).
 * 3. Ed25519-Signaturprüfung über die exakten Bytes von `package_index.json`.
 * 4. Monotonie-Prüfung (`packageSequence`, `latestYear` sowie `dataVersion` je Festivaljahr gegen Sicherheitsgrenze [PackageSecurityFloor])
 *    sowie Ablehnung abweichender Paket-Inhalte bei identischer `packageSequence`.
 * 5. Vollständige Dateibindung: Alle Pflichtdateien & Jahresdateien müssen im signierten Index enthalten sein,
 *    exakte Bytegröße und exakte SHA-256-Prüfsumme für jede Datei, keine ungeprüften Zusatzdateien.
 * 6. Vollständige Anwendung von [FestivalDataPackageValidator] (Schemata, Fachregeln, HTTPS-URLs, ID-Register).
 * 7. Identitäts- und Archivschutz gegen das bestehende Basispaket (keine entfernten IDs, unveränderliche Archivjahre).
 */
object OnlinePackageVerifier {

    private val REQUIRED_CORE_FILES = setOf(
        "manifest.json",
        "bands.json",
        "id_registry.json",
        "themes.json",
        "changelog.json"
    )

    fun decodeStrictUtf8(bytes: ByteArray, fileName: String): Pair<String?, String?> {
        if (bytes.isEmpty()) return Pair(null, "Datei '$fileName' ist leer.")
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            val text = decoder.decode(ByteBuffer.wrap(bytes)).toString()
            if (text.isBlank()) {
                Pair(null, "Datei '$fileName' enthält nur Leerzeichen.")
            } else {
                Pair(text, null)
            }
        } catch (e: CharacterCodingException) {
            Pair(null, "Datei '$fileName' enthält ungültiges UTF-8: ${e.message}")
        }
    }

    /**
     * Prüft ausschließlich `package_index.json` + `package_index.json.sig` (noch vor dem Download der Nutzdateien)
     * einschließlich dauerhafter Sicherheitsgrenze ([securityFloor]) gegen Rollbacks und Inhaltsabweichungen
     * bei identischer Sequenz.
     */
    fun verifySignedIndex(
        indexBytes: ByteArray,
        signatureText: String,
        trustedKeys: List<TrustedSigningKey>,
        expectedChannel: String,
        minPackageSequence: Int = 1,
        securityFloor: PackageSecurityFloor? = null,
    ): SignedIndexVerificationResult {
        val (indexText, utf8Error) = decodeStrictUtf8(indexBytes, "package_index.json")
        if (utf8Error != null || indexText == null) {
            return SignedIndexVerificationResult.Invalid(listOf(utf8Error ?: "Ungültiges package_index.json."))
        }

        val (index, parseErrors) = SignedPackageIndexParser.parseStrict(indexText)
        if (parseErrors.isNotEmpty() || index == null) {
            return SignedIndexVerificationResult.Invalid(parseErrors)
        }

        val errors = mutableListOf<String>()

        if (index.channel != expectedChannel) {
            errors.add("Falscher Datenkanal: erwartet '$expectedChannel', erhalten '${index.channel}'.")
        }

        val effectiveMinSeq = maxOf(minPackageSequence, securityFloor?.highestAcceptedSequence ?: 1)
        if (index.packageSequence < effectiveMinSeq) {
            errors.add(
                "Versionsrückschritt abgelehnt: Paket-Sequenz ${index.packageSequence} < akzeptierte Sicherheitsgrenze $effectiveMinSeq."
            )
        }

        if (securityFloor != null) {
            if (securityFloor.highestAcceptedLatestYear != null &&
                index.latestYear < securityFloor.highestAcceptedLatestYear
            ) {
                errors.add(
                    "Versionsrückschritt bei latestYear abgelehnt: ${index.latestYear} < ${securityFloor.highestAcceptedLatestYear}."
                )
            }
            val indexYearVersionMap = index.years.associate { it.year to it.dataVersion }
            for ((floorYear, floorVersion) in securityFloor.highestAcceptedYearVersions) {
                val candVer = indexYearVersionMap[floorYear]
                if (candVer == null) {
                    errors.add("Sicherheitsgrenze verletzt: Akzeptiertes Festivaljahr $floorYear fehlt im Paketindex.")
                } else if (candVer < floorVersion) {
                    errors.add(
                        "Versionsrückschritt für Festivaljahr $floorYear abgelehnt: dataVersion $candVer < akzeptierte Sicherheitsgrenze $floorVersion."
                    )
                }
            }
            if (index.packageSequence == securityFloor.highestAcceptedSequence) {
                val actualIndexSha = FestivalDataPackageValidator.computeSha256(indexBytes)
                if (securityFloor.highestAcceptedIndexSha256 != null &&
                    !actualIndexSha.equals(securityFloor.highestAcceptedIndexSha256, ignoreCase = true)
                ) {
                    errors.add(
                        "Abweichender Paketindex bei identischer packageSequence ${index.packageSequence} abgelehnt."
                    )
                }
                if (securityFloor.highestAcceptedFileBindings.isNotEmpty()) {
                    val actualBindings = index.files.associate { it.path to it.sha256.lowercase() }
                    val expectedBindings = securityFloor.highestAcceptedFileBindings.mapValues { it.value.lowercase() }
                    if (actualBindings != expectedBindings) {
                        errors.add(
                            "Abweichende Paket-Inhalte bei identischer packageSequence ${index.packageSequence} abgelehnt."
                        )
                    }
                }
            }
        }

        val keyEntry = trustedKeys.firstOrNull { it.keyId == index.keyId }
        if (keyEntry == null) {
            errors.add("Unbekannter Signaturschlüssel '${index.keyId}'.")
            return SignedIndexVerificationResult.Invalid(errors)
        }

        if (keyEntry.channel != expectedChannel) {
            errors.add("Signaturschlüssel '${keyEntry.keyId}' gehört zu Kanal '${keyEntry.channel}', nicht '$expectedChannel'.")
        }

        when (keyEntry.status) {
            KeyStatus.REVOKED -> errors.add("Signaturschlüssel '${keyEntry.keyId}' wurde widerrufen (REVOKED).")
            KeyStatus.ACTIVE, KeyStatus.VERIFY_ONLY -> Unit
        }

        val sigOk = Ed25519SignatureVerifier.verifyBase64(
            message = indexBytes,
            signatureBase64 = signatureText,
            publicKeyBase64 = keyEntry.publicKeyBase64,
        )
        if (!sigOk) {
            errors.add("Ed25519-Signaturprüfung für 'package_index.json' fehlgeschlagen (Schlüssel '${keyEntry.keyId}').")
        }

        return if (errors.isEmpty()) {
            SignedIndexVerificationResult.Valid(index = index, verifiedKey = keyEntry)
        } else {
            SignedIndexVerificationResult.Invalid(errors)
        }
    }

    /**
     * Prüft bei identischer `packageSequence`, dass der empfangene Paketindex exakt denselben
     * Paketinhalt (Index-Hash, Dateipfade, Größen, SHA-256-Prüfsummen, Jahresversionen) beschreibt
     * wie der aktuell aktive Bestand. Abweichende Inhalte bei gleicher Sequenz werden strikt abgelehnt.
     */
    fun verifySameSequenceMatchesActiveContent(
        candidateIndex: SignedPackageIndex,
        candidateIndexBytes: ByteArray,
        activeIndexBytes: ByteArray?,
        activeFileHashes: Map<String, String>,
        activeFileSizes: Map<String, Long>,
        activeYearVersions: Map<Int, Int>,
        activeLatestYear: Int,
    ): List<String> {
        val errors = mutableListOf<String>()
        if (activeIndexBytes != null) {
            val candSha = FestivalDataPackageValidator.computeSha256(candidateIndexBytes)
            val activeSha = FestivalDataPackageValidator.computeSha256(activeIndexBytes)
            if (!candSha.equals(activeSha, ignoreCase = true)) {
                errors.add(
                    "Abweichender Paketindex bei identischer packageSequence ${candidateIndex.packageSequence} abgelehnt."
                )
            }
        }
        if (candidateIndex.latestYear != activeLatestYear) {
            errors.add(
                "Abweichendes latestYear bei identischer packageSequence ${candidateIndex.packageSequence}: erwartet $activeLatestYear, erhalten ${candidateIndex.latestYear}."
            )
        }
        val candYearVersions = candidateIndex.years.associate { it.year to it.dataVersion }
        if (candYearVersions != activeYearVersions) {
            errors.add(
                "Abweichende Jahresdatenversionen bei identischer packageSequence ${candidateIndex.packageSequence} abgelehnt."
            )
        }
        val candBindings = candidateIndex.files.associateBy { it.path }
        if (candBindings.keys != activeFileHashes.keys) {
            errors.add(
                "Abweichende Dateiliste bei identischer packageSequence ${candidateIndex.packageSequence} abgelehnt."
            )
        } else {
            for ((path, expectedSha) in activeFileHashes) {
                val binding = candBindings[path]
                val expectedSize = activeFileSizes[path]
                if (binding == null ||
                    !binding.sha256.equals(expectedSha, ignoreCase = true) ||
                    (expectedSize != null && binding.sizeBytes != expectedSize)
                ) {
                    errors.add(
                        "Abweichender Dateiinhalt für '$path' bei identischer packageSequence ${candidateIndex.packageSequence} abgelehnt."
                    )
                }
            }
        }
        return errors
    }

    /**
     * Prüft ein vollständig heruntergeladenes oder lokal gespeichertes signiertes Datenpaket.
     */
    fun verifyCompletePackage(
        indexBytes: ByteArray,
        signatureText: String,
        fileBytesMap: Map<String, ByteArray>,
        trustedKeys: List<TrustedSigningKey>,
        expectedChannel: String,
        minPackageSequence: Int = 1,
        currentBaseline: RepositoryResult.Success? = null,
        currentYearFileHashes: Map<Int, String> = emptyMap(),
        securityFloor: PackageSecurityFloor? = null,
    ): VerifiedOnlinePackageResult {
        val indexCheck = verifySignedIndex(
            indexBytes = indexBytes,
            signatureText = signatureText,
            trustedKeys = trustedKeys,
            expectedChannel = expectedChannel,
            minPackageSequence = minPackageSequence,
            securityFloor = securityFloor,
        )
        val validIndex = when (indexCheck) {
            is SignedIndexVerificationResult.Invalid -> return VerifiedOnlinePackageResult.Invalid(indexCheck.errors)
            is SignedIndexVerificationResult.Valid -> indexCheck
        }

        val index = validIndex.index
        val errors = mutableListOf<String>()

        // 1. Exakte Dateibindung zwischen signiertem Index und übergebenen Dateien
        val boundByPath = index.files.associateBy { it.path }
        for (req in REQUIRED_CORE_FILES) {
            if (!boundByPath.containsKey(req)) {
                errors.add("Pflichtdatei '$req' ist nicht im signierten package_index.json gebunden.")
            }
        }

        val unexpectedPaths = fileBytesMap.keys - boundByPath.keys
        if (unexpectedPaths.isNotEmpty()) {
            errors.add("Ungebundene Zusatzdateien im Paket erkannt: ${unexpectedPaths.sorted().joinToString(", ")}")
        }

        val expectedChecksums = mutableMapOf<String, String>()
        var totalBytes = 0L

        for (binding in index.files) {
            val raw = fileBytesMap[binding.path]
            if (raw == null) {
                errors.add("Signierte Paketdatei '${binding.path}' fehlt.")
                continue
            }
            if (raw.size.toLong() != binding.sizeBytes) {
                errors.add(
                    "Dateigröße manipuliert oder unvollständig für '${binding.path}': erwartet ${binding.sizeBytes}, erhalten ${raw.size}."
                )
                continue
            }
            totalBytes += raw.size.toLong()
            if (totalBytes > FestivalDataPackageValidator.MAX_TOTAL_PACKAGE_SIZE_BYTES) {
                val maxMb = FestivalDataPackageValidator.MAX_TOTAL_PACKAGE_SIZE_BYTES / (1024L * 1024L)
                errors.add("Gesamtgröße des Pakets überschreitet $maxMb MB.")
                break
            }
            val actualSha = FestivalDataPackageValidator.computeSha256(raw)
            if (!actualSha.equals(binding.sha256, ignoreCase = true)) {
                errors.add(
                    "SHA-256-Abweichung (Manipulation erkannt) für '${binding.path}': erwartet ${binding.sha256}, berechnet $actualSha."
                )
                continue
            }
            expectedChecksums[binding.path] = binding.sha256
        }

        if (errors.isNotEmpty()) {
            return VerifiedOnlinePackageResult.Invalid(errors)
        }

        val expectedManifestSha = expectedChecksums["manifest.json"]
            ?: return VerifiedOnlinePackageResult.Invalid(listOf("manifest.json fehlt im signierten Paketindex."))

        // 2. Vollständige Paket-, Schema-, UTF-8-, Fach- & ID-Validierung über bestehenden Validator
        val validation = FestivalDataPackageValidator.validatePackageFiles(
            fileMap = fileBytesMap,
            expectedManifestSha256 = expectedManifestSha,
            expectedPackageChecksums = expectedChecksums,
        )

        val validPkg = when (validation) {
            is PackageValidationResult.Error -> return VerifiedOnlinePackageResult.Invalid(validation.errors)
            is PackageValidationResult.Success -> validation
        }

        // 3. Abgleich zwischen signiertem Index und manifest.json
        if (validPkg.manifest.latestYear != index.latestYear) {
            errors.add(
                "latestYear-Abweichung zwischen package_index.json (${index.latestYear}) und manifest.json (${validPkg.manifest.latestYear})."
            )
        }
        val idxYearsSet = index.years.map { Triple(it.year, it.festivalId, it.dataVersion) }.toSet()
        val manYearsSet = validPkg.manifest.years.map { Triple(it.year, it.festivalId, it.dataVersion) }.toSet()
        if (idxYearsSet != manYearsSet) {
            errors.add("Jahres-/Versionsliste in package_index.json stimmt nicht mit manifest.json überein.")
        }
        for (yr in validPkg.manifest.years) {
            if (!boundByPath.containsKey(yr.dataUrl)) {
                errors.add("Jahresdatei '${yr.dataUrl}' ist nicht kryptografisch im package_index.json gebunden.")
            }
        }

        // 4. Schutz bestehender Identitäten, Versionsmonotonie & historischer Archivdaten gegen aktuelle Basis
        if (currentBaseline != null) {
            errors.addAll(
                validateBaselineContinuity(
                    baseline = currentBaseline,
                    candidate = validPkg,
                    candidateFileMap = fileBytesMap,
                    baselineYearFileHashes = currentYearFileHashes,
                )
            )
        }

        return if (errors.isEmpty()) {
            VerifiedOnlinePackageResult.Valid(
                index = index,
                verifiedKey = validIndex.verifiedKey,
                validatedPackage = validPkg,
                indexBytes = indexBytes.copyOf(),
                signatureText = signatureText.trim() + "\n",
                fileBytesMap = fileBytesMap.mapValues { it.value.copyOf() },
            )
        } else {
            VerifiedOnlinePackageResult.Invalid(errors)
        }
    }

    private fun validateBaselineContinuity(
        baseline: RepositoryResult.Success,
        candidate: PackageValidationResult.Success,
        candidateFileMap: Map<String, ByteArray>,
        baselineYearFileHashes: Map<Int, String>,
    ): List<String> {
        val errors = mutableListOf<String>()

        if (candidate.manifest.latestYear < baseline.manifest.latestYear) {
            errors.add(
                "Versionsrückschritt: latestYear fiel von ${baseline.manifest.latestYear} auf ${candidate.manifest.latestYear}."
            )
        }

        val candManifestByYear = candidate.manifest.years.associateBy { it.year }
        val baseYearDataByYear = baseline.yearDataList.associate { it.first.year to it.first }

        for (baseManYr in baseline.manifest.years) {
            val candManYr = candManifestByYear[baseManYr.year]
            if (candManYr == null) {
                errors.add("Historischer Bestandsschutz verletzt: Festivaljahr ${baseManYr.year} wurde entfernt.")
                continue
            }
            if (candManYr.dataVersion < baseManYr.dataVersion) {
                errors.add(
                    "Versionsrückschritt für Festivaljahr ${baseManYr.year}: dataVersion ${candManYr.dataVersion} < ${baseManYr.dataVersion}."
                )
            }
            val baseYearData = baseYearDataByYear[baseManYr.year]
            val isArchived = baseYearData?.programStatus == ProgramStatus.ARCHIVED
            if (isArchived) {
                if (candManYr.dataVersion != baseManYr.dataVersion) {
                    errors.add("Archivschutz verletzt: dataVersion des Archivjahres ${baseManYr.year} wurde geändert.")
                }
                val expectedBaseSha = baselineYearFileHashes[baseManYr.year] ?: baseManYr.checksumSha256
                val candBytes = candidateFileMap[candManYr.dataUrl]
                if (expectedBaseSha != null && candBytes != null) {
                    val actualCandSha = FestivalDataPackageValidator.computeSha256(candBytes)
                    if (!actualCandSha.equals(expectedBaseSha, ignoreCase = true)) {
                        errors.add(
                            "Archivschutz verletzt: Historische Datei '${candManYr.dataUrl}' (Jahr ${baseManYr.year}) wurde verändert."
                        )
                    }
                }
            }
        }

        // Identitätsschutz: Bestehende bandIds und eventIds dürfen niemals entfernt oder umgewidmet werden
        val candBandIds = candidate.registry.getAllBands().map { it.bandId }.toSet()
        for (baseBand in baseline.registry.getAllBands()) {
            if (baseBand.bandId !in candBandIds) {
                errors.add("Identitätsschutz verletzt: Bestehende bandId '${baseBand.bandId}' fehlt im neuen Datenpaket.")
            }
        }

        val candEventsById = candidate.registry.getAllEvents().associateBy { it.eventId }
        for (baseEvt in baseline.registry.getAllEvents()) {
            val candEvt = candEventsById[baseEvt.eventId]
            if (candEvt == null) {
                errors.add("Identitätsschutz verletzt: Bestehende eventId '${baseEvt.eventId}' fehlt im neuen Datenpaket.")
            } else {
                if (candEvt.festivalId != baseEvt.festivalId ||
                    candEvt.bandId != baseEvt.bandId ||
                    candEvt.type != baseEvt.type ||
                    candEvt.slotIndex != baseEvt.slotIndex
                ) {
                    errors.add(
                        "Identitätsschutz verletzt: Unveränderliche Zuordnung von eventId '${baseEvt.eventId}' wurde geändert."
                    )
                }
            }
        }

        return errors
    }
}

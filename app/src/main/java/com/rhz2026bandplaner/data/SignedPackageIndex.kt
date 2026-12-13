package com.rhz2026bandplaner.data

import com.fasterxml.jackson.databind.JsonNode

enum class KeyStatus {
    ACTIVE,
    VERIFY_ONLY,
    REVOKED
}

/**
 * Vertrauenswürdiger öffentlicher Ed25519-Schlüssel zur Signaturprüfung.
 * Unterstützt nahtlosen Schlüsselwechsel über [keyId] und [status] ([KeyStatus.ACTIVE] / [KeyStatus.VERIFY_ONLY] / [KeyStatus.REVOKED]).
 */
data class TrustedSigningKey(
    val keyId: String,
    val publicKeyBase64: String,
    val channel: String,
    val status: KeyStatus = KeyStatus.ACTIVE,
)

data class SignedYearSummary(
    val festivalId: String,
    val year: Int,
    val dataVersion: Int,
)

data class SignedFileBinding(
    val path: String,
    val sizeBytes: Long,
    val sha256: String,
)

data class SignedPackageIndex(
    val schemaVersion: Int,
    val channel: String,
    val packageSequence: Int,
    val publishedAt: String,
    val keyId: String,
    val latestYear: Int,
    val years: List<SignedYearSummary>,
    val files: List<SignedFileBinding>,
)

object SignedPackageIndexParser {

    /**
     * Parst und validiert `package_index.json` strikt gegen `package_index.schema.json`
     * (inkl. Ablehnung doppelter JSON-Schlüssel, Zusatzfelder, ungültiger Zeitstempel und ungültiger Pfadzeichen).
     */
    fun parseStrict(jsonText: String): Pair<SignedPackageIndex?, List<String>> {
        val (schemaResult, rootNode) = JsonSchemaValidator.validateAndGetNode(jsonText, SchemaType.PACKAGE_INDEX)
        if (!schemaResult.isValid || rootNode == null) {
            return Pair(
                null,
                schemaResult.errors.map { "package_index.json [${it.path}]: ${it.message}" }
            )
        }

        val errors = mutableListOf<String>()
        val schemaVersion = rootNode.get("schemaVersion").asInt()
        val channel = rootNode.get("channel").asText()
        val packageSequence = rootNode.get("packageSequence").asInt()
        val publishedAt = rootNode.get("publishedAt").asText()
        val keyId = rootNode.get("keyId").asText()
        val latestYear = rootNode.get("latestYear").asInt()

        val years = mutableListOf<SignedYearSummary>()
        val seenYears = mutableSetOf<Int>()
        val seenFestIds = mutableSetOf<String>()
        val yearsNode: JsonNode = rootNode.get("years")
        for (item in yearsNode) {
            val fid = item.get("festivalId").asText()
            val yr = item.get("year").asInt()
            val ver = item.get("dataVersion").asInt()
            if (!seenYears.add(yr)) {
                errors.add("package_index.json: Doppeltes Jahr $yr in 'years'.")
            }
            if (!seenFestIds.add(fid)) {
                errors.add("package_index.json: Doppelte festivalId '$fid' in 'years'.")
            }
            years.add(SignedYearSummary(festivalId = fid, year = yr, dataVersion = ver))
        }

        if (years.isEmpty()) {
            errors.add("package_index.json: 'years' darf nicht leer sein.")
        } else if (!seenYears.contains(latestYear)) {
            errors.add("package_index.json: latestYear ($latestYear) ist nicht in 'years' enthalten.")
        }

        val files = mutableListOf<SignedFileBinding>()
        val seenPaths = mutableSetOf<String>()
        var totalDeclaredSize = 0L
        var coreFileCount = 0
        var mediaFileCount = 0
        val filesNode: JsonNode = rootNode.get("files")
        for (item in filesNode) {
            val path = item.get("path").asText()
            val sizeBytes = item.get("sizeBytes").asLong()
            val sha256 = item.get("sha256").asText()

            if (!isSafePackageRelativePath(path)) {
                errors.add("package_index.json: Unzulässiger relativer Dateipfad '$path'.")
                continue
            }
            if (!seenPaths.add(path)) {
                errors.add("package_index.json: Doppelter Dateieintrag '$path' in 'files'.")
                continue
            }
            if (sizeBytes <= 0L || sizeBytes > FestivalDataPackageValidator.MAX_FILE_SIZE_BYTES) {
                errors.add("package_index.json: Dateigröße für '$path' außerhalb des erlaubten Bereichs ($sizeBytes Bytes).")
                continue
            }
            if (MediaValidator.isAllowedBinaryMediaPath(path)) {
                mediaFileCount++
                if (sizeBytes > ImageCacheManager.MAX_SINGLE_FILE_BYTES) {
                    errors.add("package_index.json: Mediendatei '$path' überschreitet das 2-MB-Limit ($sizeBytes Bytes).")
                    continue
                }
            } else {
                coreFileCount++
            }
            totalDeclaredSize += sizeBytes
            if (totalDeclaredSize > FestivalDataPackageValidator.MAX_TOTAL_PACKAGE_SIZE_BYTES) {
                val maxMb = FestivalDataPackageValidator.MAX_TOTAL_PACKAGE_SIZE_BYTES / (1024L * 1024L)
                errors.add("package_index.json: Deklarierte Gesamtgröße überschreitet $maxMb MB.")
                break
            }
            files.add(SignedFileBinding(path = path, sizeBytes = sizeBytes, sha256 = sha256))
        }

        if (coreFileCount > FestivalDataPackageValidator.MAX_CORE_PACKAGE_FILE_COUNT) {
            errors.add("package_index.json: Zu viele Kern-Dateien deklariert ($coreFileCount > ${FestivalDataPackageValidator.MAX_CORE_PACKAGE_FILE_COUNT}).")
        }
        if (mediaFileCount > FestivalDataPackageValidator.MAX_MEDIA_FILES_PER_PACKAGE) {
            errors.add("package_index.json: Zu viele Medien-Dateien deklariert ($mediaFileCount > ${FestivalDataPackageValidator.MAX_MEDIA_FILES_PER_PACKAGE}).")
        }
        if (files.size > FestivalDataPackageValidator.MAX_PACKAGE_FILE_COUNT) {
            errors.add("package_index.json: Zu viele Dateien deklariert (${files.size} > ${FestivalDataPackageValidator.MAX_PACKAGE_FILE_COUNT}).")
        }

        if (errors.isNotEmpty()) {
            return Pair(null, errors)
        }

        return Pair(
            SignedPackageIndex(
                schemaVersion = schemaVersion,
                channel = channel,
                packageSequence = packageSequence,
                publishedAt = publishedAt,
                keyId = keyId,
                latestYear = latestYear,
                years = years,
                files = files,
            ),
            emptyList()
        )
    }

    fun isSafePackageRelativePath(path: String): Boolean {
        if (path.isBlank()) return false
        if (path.startsWith("/") || path.startsWith("\\")) return false
        if (path.contains("..") || path.contains("\\") || path.contains(":")) return false
        if (path.any { it.code < 0x20 || it.code == 0x7F }) return false
        return path.split("/").all { segment ->
            segment.isNotEmpty() && segment != "." && segment != ".."
        }
    }
}

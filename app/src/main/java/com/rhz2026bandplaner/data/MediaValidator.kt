package com.rhz2026bandplaner.data

import java.net.InetAddress
import java.net.URI

sealed class MediaValidationResult {
    data class Success(
        val approvedImages: List<BandImage>,
        val unapprovedImages: List<BandImage> = emptyList(),
        val warnings: List<String> = emptyList(),
    ) : MediaValidationResult()

    data class Error(
        val errors: List<String>,
        val warnings: List<String> = emptyList(),
    ) : MediaValidationResult()
}

data class DetailedMediaResult(
    val approvedImages: List<BandImage> = emptyList(),
    val unapprovedImages: List<BandImage> = emptyList(),
    val invalidImages: List<BandImage> = emptyList(),
    val revokedImages: List<BandImage> = emptyList(),
    val warnings: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
)

/**
 * UI-unabhängige Validierung von Medien, Lizenzen, Quellenangaben und inhaltsgebundenen Freigaben.
 *
 * Regeln:
 * - Sichere HTTPS-URLs: Externe Bilder, Logo-URLs, Quell-URLs und Lizenz-URLs müssen ein absolutes HTTPS-Schema
 *   mit gültigem Host ohne eingebettete Zugangsdaten oder Steuerzeichen besitzen.
 * - Unsichere Schemata ('file://', 'content://', 'javascript:', 'data:', 'http://') sowie lokale/private Ziele
 *   ('localhost', '*.local', private/Loopback/Link-Local-IPs) werden für Medien-URLs abgelehnt.
 * - Prüfsummen: Fehlende Prüfsumme (null) ist für unfreigegebene Einträge erlaubt; für eine Freigabe ist
 *   eine gültige 64-stellige SHA-256-Prüfsumme verpflichtend.
 * - Generische Lizenzangaben wie reines "Attribution" ohne standardisierte SPDX-/Lizenz-URL reichen
 *   NIEMALS für eine Freigabe aus.
 * - Inhaltsgebundene Freigabe ([MediaVerification]): Ein rohes `isApproved`-Flag aus JSON wird ignoriert.
 *   Erst bei vollständig bestandener Verifikation (inkl. `approvalSha256` und optionaler Paket-Binärdatei)
 *   wird ein Bild zur Anzeige freigegeben. Widerrufene Bilder (`REVOKED`) werden gesperrt und bereinigt.
 */
object MediaValidator {

    private val HEX_64_REGEX = Regex("^[a-fA-F0-9]{64}$")
    private val BINARY_MEDIA_PATH_REGEX = Regex("^band_images/[a-zA-Z0-9._-]+\\.(jpg|jpeg|png|webp)$")
    private val IPV4_LITERAL_REGEX = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    private val GENERIC_FORBIDDEN_LICENSE_NAMES = setOf(
        "attribution",
        "attribution only",
        "unknown",
        "unbekannt",
        "copyright",
        "copyrighted",
        "all rights reserved",
        "fair use",
        "promotional",
        "promo",
        "press",
    )

    private val APPROVED_SPDX_LICENSES = setOf(
        "CC-BY-2.0",
        "CC-BY-2.5",
        "CC-BY-3.0",
        "CC-BY-3.0-DE",
        "CC-BY-4.0",
        "CC-BY-SA-2.0",
        "CC-BY-SA-2.5",
        "CC-BY-SA-3.0",
        "CC-BY-SA-3.0-DE",
        "CC-BY-SA-4.0",
        "CC0-1.0",
        "FAL-1.3",
    )

    fun isSecureUrl(url: String?): Boolean {
        if (url == null) return false
        if (url.startsWith(" ") || url.endsWith(" ") || url.contains(" ") || url.contains("\t") || url.contains("\r") || url.contains("\n")) {
            return false
        }
        return try {
            val uri = URI(url)
            if (!uri.isAbsolute) return false
            val scheme = uri.scheme?.lowercase()
            if (scheme != "https") return false
            val host = uri.host
            if (host.isNullOrBlank()) return false
            val userInfo = uri.rawUserInfo
            if (userInfo != null) return false
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Strengere URL-Prüfung für Medien- und Download-URLs: blockiert zusätzlich localhost,
     * lokale Domains sowie private/Loopback/Link-Local/Multicast-IP-Literale (SSRF-Schutz).
     */
    fun isSafeImageUrl(url: String?): Boolean {
        if (!isSecureUrl(url)) return false
        val host = try {
            URI(url!!).host?.lowercase()?.trimEnd('.')
        } catch (_: Exception) {
            null
        } ?: return false
        if (host.isBlank()) return false
        return !isLocalOrPrivateHostLiteral(host)
    }

    fun isLocalOrPrivateHostLiteral(rawHost: String): Boolean {
        val host = rawHost.lowercase().trim().removePrefix("[").removeSuffix("]").trimEnd('.')
        if (host.isBlank()) return true
        if (host == "localhost" ||
            host.endsWith(".localhost") ||
            host.endsWith(".local") ||
            host.endsWith(".internal") ||
            host.endsWith(".home.arpa")
        ) {
            return true
        }
        // IPv4 literal check
        if (IPV4_LITERAL_REGEX.matches(host)) {
            val parts = host.split(".").map { it.toIntOrNull() ?: return true }
            if (parts.any { it !in 0..255 }) return true
            val (a, b, _, _) = parts
            if (a == 0 || a == 10 || a == 127) return true
            if (a == 169 && b == 254) return true
            if (a == 172 && b in 16..31) return true
            if (a == 192 && b == 168) return true
            if (a == 100 && b in 64..127) return true // CGNAT
            if (a >= 224) return true // Multicast & Reserved
            return false
        }
        // IPv6 literal check
        if (host.contains(":")) {
            return try {
                val addr = InetAddress.getByName(host)
                isNonPublicAddress(addr)
            } catch (_: Exception) {
                true
            }
        }
        return false
    }

    fun isNonPublicAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress ||
            addr.isLoopbackAddress ||
            addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress ||
            addr.isMulticastAddress
        ) {
            return true
        }
        val bytes = addr.address
        if (bytes.size == 4) {
            val a = bytes[0].toInt() and 0xFF
            val b = bytes[1].toInt() and 0xFF
            if (a == 0 || a == 10 || a == 127) return true
            if (a == 169 && b == 254) return true
            if (a == 172 && b in 16..31) return true
            if (a == 192 && b == 168) return true
            if (a == 100 && b in 64..127) return true
            if (a >= 224) return true
        } else if (bytes.size == 16) {
            val first = bytes[0].toInt() and 0xFF
            // Unique Local Addresses fc00::/7
            if ((first and 0xFE) == 0xFC) return true
        }
        return false
    }

    fun isAllowedBinaryMediaPath(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        if (path.contains("..") || path.startsWith("/") || path.contains("\\") || path.contains(":")) return false
        return BINARY_MEDIA_PATH_REGEX.matches(path)
    }

    fun detectImageMimeFromMagicBytes(bytes: ByteArray): String? {
        if (bytes.size < 12) return null
        // JPEG: FF D8 FF
        if ((bytes[0].toInt() and 0xFF) == 0xFF &&
            (bytes[1].toInt() and 0xFF) == 0xD8 &&
            (bytes[2].toInt() and 0xFF) == 0xFF
        ) {
            return "image/jpeg"
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((bytes[0].toInt() and 0xFF) == 0x89 &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() &&
            bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0x0A.toByte()
        ) {
            return "image/png"
        }
        // WEBP: RIFF....WEBP
        if (bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
        ) {
            return "image/webp"
        }
        return null
    }

    fun isValidImageMagicBytes(bytes: ByteArray, expectedPathOrMime: String? = null): Boolean {
        val detected = detectImageMimeFromMagicBytes(bytes) ?: return false
        if (expectedPathOrMime.isNullOrBlank()) return true
        val lower = expectedPathOrMime.lowercase()
        return when {
            lower == "image/jpeg" || lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> detected == "image/jpeg"
            lower == "image/png" || lower.endsWith(".png") -> detected == "image/png"
            lower == "image/webp" || lower.endsWith(".webp") -> detected == "image/webp"
            else -> false
        }
    }

    fun isValidChecksum(checksum: String?): Boolean {
        if (checksum == null) return true
        if (checksum.isEmpty()) return false
        return HEX_64_REGEX.matches(checksum)
    }

    fun isLicenseInfoComplete(license: LicenseInfo?): Boolean {
        if (license == null) return false
        if (license.licenseName.isBlank()) return false
        val hasUrl = !license.url.isNullOrBlank() && isSecureUrl(license.url)
        val hasSpdx = !license.spdxId.isNullOrBlank()
        val hasAttribution = !license.attributionText.isNullOrBlank()
        return hasUrl || hasSpdx || hasAttribution
    }

    /**
     * Strenger Lizenz- und Rechtecheck für freigegebene Bandbilder (Phase 09D).
     * Lehnt generische Angaben wie bloßes "Attribution" strikt ab und fordert Urheber,
     * HTTPS-Quell-URL, eindeutige Lizenz mit SPDX-ID, HTTPS-Lizenz-URL und Namensnennungstext.
     */
    fun isLicenseCompleteForApproval(
        license: LicenseInfo?,
        author: String?,
        sourceUrl: String?,
    ): Boolean {
        if (license == null) return false
        val cleanName = license.licenseName.trim()
        if (cleanName.isBlank()) return false
        if (cleanName.lowercase() in GENERIC_FORBIDDEN_LICENSE_NAMES) return false
        if (author.isNullOrBlank()) return false
        if (!isSafeImageUrl(sourceUrl)) return false
        val spdx = license.spdxId?.trim()?.uppercase() ?: return false
        if (spdx !in APPROVED_SPDX_LICENSES) return false
        if (!isSafeImageUrl(license.url)) return false
        if (license.attributionText.isNullOrBlank()) return false
        return true
    }

    fun validateLicenseInfo(
        license: LicenseInfo?,
        context: String,
    ): Pair<List<String>, List<String>> {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (license == null) return Pair(errors, warnings)

        if (license.licenseName.isBlank()) {
            errors.add("$context: Lizenzbezeichnung ist leer.")
        }

        if (!license.url.isNullOrBlank() && !isSecureUrl(license.url)) {
            errors.add("$context: Unsichere oder ungültige Lizenz-URL '${license.url}'.")
        }

        if (!isLicenseInfoComplete(license)) {
            warnings.add("$context: Unvollständige Lizenzinformationen (Name vorhanden, aber URL/SPDX/Namensnennung fehlen).")
        }

        return Pair(errors, warnings)
    }

    fun validateDataSourceRef(
        ref: DataSourceRef,
        context: String,
    ): Pair<List<String>, List<String>> {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (ref.sourceId.isBlank()) {
            errors.add("$context: Quelle hat leere 'sourceId'.")
        }
        if (ref.sourceName.isBlank()) {
            errors.add("$context: Quelle '${ref.sourceId}' hat leeren Namen.")
        }
        if (!ref.url.isNullOrBlank() && !isSecureUrl(ref.url)) {
            errors.add("$context: Unsichere Quell-URL '${ref.url}'.")
        }

        val (licErr, licWarn) = validateLicenseInfo(ref.license, "$context (Quelle '${ref.sourceId}')")
        errors.addAll(licErr)
        warnings.addAll(licWarn)

        return Pair(errors, warnings)
    }

    fun validateImage(
        image: BandImage,
        bandId: String,
    ): Pair<List<String>, List<String>> {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (image.imageId.isBlank()) {
            errors.add("Band '$bandId': Bild mit leerer 'imageId' gefunden.")
        }

        if (image.url.isBlank()) {
            errors.add("Band '$bandId', Bild '${image.imageId}': URL ist leer.")
        } else if (!isSafeImageUrl(image.url)) {
            errors.add("Band '$bandId', Bild '${image.imageId}': Unzulässige oder unsichere Bild-URL '${image.url}'.")
        }

        if (!image.sourceUrl.isNullOrBlank() && !isSafeImageUrl(image.sourceUrl)) {
            errors.add("Band '$bandId', Bild '${image.imageId}': Unsichere Quell-URL '${image.sourceUrl}'.")
        }

        if (image.localAssetPath != null && !isAllowedBinaryMediaPath(image.localAssetPath)) {
            errors.add("Band '$bandId', Bild '${image.imageId}': Unzulässiger lokaler Medienpfad '${image.localAssetPath}'.")
        }

        if (image.width != null && (image.width < 1 || image.width > ImageCacheManager.MAX_IMAGE_DIMENSION)) {
            errors.add("Band '$bandId', Bild '${image.imageId}': Ungültige Bildbreite ${image.width} px.")
        }

        if (image.height != null && (image.height < 1 || image.height > ImageCacheManager.MAX_IMAGE_DIMENSION)) {
            errors.add("Band '$bandId', Bild '${image.imageId}': Ungültige Bildhöhe ${image.height} px.")
        }

        if (image.fileSizeBytes != null && (image.fileSizeBytes < 1L || image.fileSizeBytes > ImageCacheManager.MAX_SINGLE_FILE_BYTES)) {
            errors.add("Band '$bandId', Bild '${image.imageId}': Ungültige Dateigröße ${image.fileSizeBytes} Bytes.")
        }

        if (image.focalBiasY != null && (image.focalBiasY.isNaN() || image.focalBiasY < 0f || image.focalBiasY > 1f)) {
            errors.add("Band '$bandId', Bild '${image.imageId}': Ungültiger focalBiasY-Wert ${image.focalBiasY}.")
        }

        val (licErr, licWarn) = validateLicenseInfo(image.license, "Band '$bandId', Bild '${image.imageId}'")
        errors.addAll(licErr)
        warnings.addAll(licWarn)

        if (image.checksum != null && !isValidChecksum(image.checksum)) {
            errors.add("Band '$bandId', Bild '${image.imageId}': Ungültiges SHA-256-Prüfsummenformat '${image.checksum}'.")
        }

        if (!isLicenseInfoComplete(image.license)) {
            warnings.add("Band '$bandId', Bild '${image.imageId}': Ungeklärte Lizenzen / Namensnennung (Bild verbleibt als unapproved).")
        }

        return Pair(errors, warnings)
    }

    fun validateBandMedia(band: Band): Pair<List<String>, List<String>> {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (!band.logoUrl.isNullOrBlank() && !isSecureUrl(band.logoUrl)) {
            errors.add("Band '${band.bandId}': Unsichere Logo-URL '${band.logoUrl}'.")
        }

        for (src in band.sources) {
            val (srcErr, srcWarn) = validateDataSourceRef(src, "Band '${band.bandId}'")
            errors.addAll(srcErr)
            warnings.addAll(srcWarn)
        }

        return Pair(errors, warnings)
    }

    fun validateBandImages(
        images: List<BandImage>,
        bandId: String,
    ): MediaValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val approvedImages = mutableListOf<BandImage>()
        val unapprovedImages = mutableListOf<BandImage>()

        val duplicateImageIds = images.map { it.imageId }.groupingBy { it }.eachCount().filter { it.value > 1 }
        duplicateImageIds.forEach { (id, count) ->
            errors.add("Band '$bandId': Doppelte Bild-ID '$id' ($count Mal) gefunden.")
        }

        for (img in images) {
            val (imgErrors, imgWarnings) = validateImage(img, bandId)
            errors.addAll(imgErrors)
            warnings.addAll(imgWarnings)

            if (imgErrors.isEmpty()) {
                if (isLicenseInfoComplete(img.license) && img.isApproved) {
                    approvedImages.add(img)
                } else {
                    if (!img.isApproved && isLicenseInfoComplete(img.license)) {
                        warnings.add("Band '$bandId', Bild '${img.imageId}': Vollständige Lizenzmetadaten vorhanden, aber keine ausdrückliche Nutzungsfreigabe (isApproved = false). Bild verbleibt als unapproved.")
                    }
                    unapprovedImages.add(img)
                }
            }
        }

        return if (errors.isNotEmpty()) {
            MediaValidationResult.Error(errors = errors, warnings = warnings)
        } else {
            MediaValidationResult.Success(
                approvedImages = approvedImages,
                unapprovedImages = unapprovedImages,
                warnings = warnings
            )
        }
    }

    fun validateBandImagesDetailed(
        images: List<BandImage>,
        bandId: String,
    ): DetailedMediaResult {
        return validateBandImagesDetailed(
            images = images,
            bandId = bandId,
            packageFileMap = null,
            promoteVerifiedEntries = false,
        )
    }

    /**
     * Vollständige paketbezogene Medienprüfung mit inhaltsgebundener Freigabe- und Widerrufslogik.
     *
     * @param packageFileMap Optionaler Inhalt des geprüften Datenpakets zur Verifikation von `localAssetPath`-Binärdateien.
     * @param promoteVerifiedEntries Wenn `true` (ausschließlich nach Paket-Integritätsprüfung im [FestivalDataPackageValidator]),
     *   werden Einträge mit vollständig verifizierter [MediaVerification] (`status == VERIFIED`) zu `isApproved = true` erhoben.
     */
    fun validateBandImagesDetailed(
        images: List<BandImage>,
        bandId: String,
        packageFileMap: Map<String, ByteArray>? = null,
        promoteVerifiedEntries: Boolean = false,
    ): DetailedMediaResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val approvedImages = mutableListOf<BandImage>()
        val unapprovedImages = mutableListOf<BandImage>()
        val invalidImages = mutableListOf<BandImage>()
        val revokedImages = mutableListOf<BandImage>()

        val duplicateImageIds = images.map { it.imageId }.groupingBy { it }.eachCount().filter { it.value > 1 }
        duplicateImageIds.forEach { (id, count) ->
            errors.add("Band '$bandId': Doppelte Bild-ID '$id' ($count Mal) gefunden.")
        }

        for (img in images) {
            val verification = img.mediaVerification

            // 1. Widerrufene Bilder haben stets Vorrang: sofort sperren und zur Cache-Bereinigung erfassen
            if (verification != null && verification.isRevoked) {
                if (verification.isValidRevocationFor(bandId, img)) {
                    revokedImages.add(img.copy(isApproved = false))
                    warnings.add(
                        "Band '$bandId', Bild '${img.imageId}': Bild wurde widerrufen (${verification.revocationReason ?: "ohne Begründung"}) und gesperrt."
                    )
                } else {
                    invalidImages.add(img.copy(isApproved = false))
                    warnings.add(
                        "Band '$bandId', Bild '${img.imageId}': Ungültiger Widerrufsnachweis isoliert."
                    )
                }
                continue
            }

            val (imgErrors, imgWarnings) = validateImage(img, bandId)
            warnings.addAll(imgWarnings)

            if (imgErrors.isNotEmpty()) {
                invalidImages.add(img.copy(isApproved = false))
                warnings.addAll(imgErrors.map { "Isoliertes ungültiges Bild '${img.imageId}' bei Band '$bandId': $it" })
                continue
            }

            if (promoteVerifiedEntries) {
                if (verification == null) {
                    unapprovedImages.add(img.copy(isApproved = false))
                    warnings.add(
                        "Band '$bandId', Bild '${img.imageId}': Kein verifizierter Medienfreigabenachweis (mediaVerification) vorhanden; Bild verbleibt als unapproved."
                    )
                    continue
                }

                val approvalErrors = verifyApprovalInPackage(bandId, img, verification, packageFileMap)
                if (approvalErrors.isEmpty()) {
                    approvedImages.add(img.copy(isApproved = true))
                } else {
                    invalidImages.add(img.copy(isApproved = false))
                    warnings.addAll(
                        approvalErrors.map { "Isolierte ungültige Medienfreigabe für '${img.imageId}' bei Band '$bandId': $it" }
                    )
                }
            } else {
                if (isLicenseInfoComplete(img.license) && img.isApproved) {
                    approvedImages.add(img)
                } else {
                    if (!img.isApproved && isLicenseInfoComplete(img.license)) {
                        warnings.add("Band '$bandId', Bild '${img.imageId}': Vollständige Lizenzmetadaten vorhanden, aber keine ausdrückliche Nutzungsfreigabe (isApproved = false). Bild verbleibt als unapproved.")
                    }
                    unapprovedImages.add(img)
                }
            }
        }

        return DetailedMediaResult(
            approvedImages = approvedImages,
            unapprovedImages = unapprovedImages,
            invalidImages = invalidImages,
            revokedImages = revokedImages,
            warnings = warnings,
            errors = errors
        )
    }

    private fun verifyApprovalInPackage(
        bandId: String,
        img: BandImage,
        verification: MediaVerification,
        packageFileMap: Map<String, ByteArray>?,
    ): List<String> {
        val reasons = mutableListOf<String>()

        if (!isLicenseCompleteForApproval(img.license, img.author, img.sourceUrl)) {
            reasons.add("Unvollständige oder generische Lizenz-/Urheberangaben (z. B. bloßes 'Attribution' unzulässig).")
        }

        if (!verification.isValidVerifiedFor(bandId, img)) {
            reasons.add("Inhaltsgebundene mediaVerification (bandId, imageId, SHA-256 oder approvalSha256) ungültig.")
        }

        val localPath = img.localAssetPath
        if (localPath != null) {
            if (!isAllowedBinaryMediaPath(localPath)) {
                reasons.add("Unzulässiger localAssetPath '$localPath'.")
            } else if (packageFileMap != null) {
                val rawBytes = packageFileMap[localPath]
                if (rawBytes == null) {
                    reasons.add("Referenzierte Paket-Bilddatei '$localPath' fehlt im Datenpaket.")
                } else {
                    if (rawBytes.size > ImageCacheManager.MAX_SINGLE_FILE_BYTES) {
                        reasons.add("Paket-Bilddatei '$localPath' überschreitet 2 MB Einzeldateilimit.")
                    }
                    if (!isValidImageMagicBytes(rawBytes, localPath)) {
                        reasons.add("Paket-Bilddatei '$localPath' besitzt ungültige Bild-Header (Magic Bytes).")
                    }
                    if (img.mimeType != null && !isValidImageMagicBytes(rawBytes, img.mimeType)) {
                        reasons.add("MIME-Typ '${img.mimeType}' passt nicht zu den tatsächlichen Bild-Bytes von '$localPath'.")
                    }
                    val actualSha = FestivalDataPackageValidator.computeSha256(rawBytes)
                    if (!actualSha.equals(img.checksum, ignoreCase = true)) {
                        reasons.add("SHA-256 der Paket-Bilddatei '$localPath' weicht von checksum ab.")
                    }
                    if (img.fileSizeBytes != null && rawBytes.size.toLong() != img.fileSizeBytes) {
                        reasons.add("Dateigröße von '$localPath' (${rawBytes.size}) weicht von fileSizeBytes (${img.fileSizeBytes}) ab.")
                    }
                }
            }
        }

        return reasons
    }
}

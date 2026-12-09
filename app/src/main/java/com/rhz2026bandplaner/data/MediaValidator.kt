package com.rhz2026bandplaner.data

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
    val warnings: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
)

/**
 * UI-unabhängige Validierung von Medien, Lizenzen und Quellenangaben.
 *
 * Regeln:
 * - Sichere HTTPS-URLs: Externe Bilder, Logo-URLs, Quell-URLs und Lizenz-URLs müssen ein absolutes HTTPS-Schema
 *   mit gültigem Host ohne eingebettete Zugangsdaten oder Steuerzeichen besitzen.
 * - Unsichere Schemata ('file://', 'content://', 'javascript:', 'data:', 'http://') werden abgelehnt.
 * - Prüfsummen: Fehlende Prüfsumme (null) ist erlaubt. Eine ausdrücklich angegebene leere ("") oder ungültige Prüfsumme wird abgelehnt.
 * - Eindeutige Bild-IDs: Jedes Bild einer Band muss eine eindeutige 'imageId' besitzen.
 * - Nutzungssicherheit: Eine nicht leere Lizenzbezeichnung allein reicht nicht für eine automatische Nutzung aus.
 *   Bilder ohne vollständige Lizenz- oder Quellenangabe werden als 'unapprovedImage' erfasst. Ungeklärte Bilder
 *   machen die übrigen Künstlerdaten nicht unbrauchbar.
 */
object MediaValidator {

    private val HEX_64_REGEX = Regex("^[a-fA-F0-9]{64}$")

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
        } else if (!isSecureUrl(image.url)) {
            errors.add("Band '$bandId', Bild '${image.imageId}': Unzulässige oder unsichere Bild-URL '${image.url}'.")
        }

        if (!image.sourceUrl.isNullOrBlank() && !isSecureUrl(image.sourceUrl)) {
            errors.add("Band '$bandId', Bild '${image.imageId}': Unsichere Quell-URL '${image.sourceUrl}'.")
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
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val approvedImages = mutableListOf<BandImage>()
        val unapprovedImages = mutableListOf<BandImage>()
        val invalidImages = mutableListOf<BandImage>()

        val duplicateImageIds = images.map { it.imageId }.groupingBy { it }.eachCount().filter { it.value > 1 }
        duplicateImageIds.forEach { (id, count) ->
            errors.add("Band '$bandId': Doppelte Bild-ID '$id' ($count Mal) gefunden.")
        }

        for (img in images) {
            val (imgErrors, imgWarnings) = validateImage(img, bandId)
            warnings.addAll(imgWarnings)

            if (imgErrors.isNotEmpty()) {
                invalidImages.add(img)
                warnings.addAll(imgErrors.map { "Isoliertes ungültiges Bild '${img.imageId}' bei Band '$bandId': $it" })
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
            warnings = warnings,
            errors = errors
        )
    }
}

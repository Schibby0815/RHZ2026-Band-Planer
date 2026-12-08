package com.rhz2026bandplaner.data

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

/**
 * UI-unabhängige Validierung von Medien, Lizenzen und Quellenangaben.
 *
 * Regeln:
 * - Sichere HTTPS-URLs: Externe Bilder, Quell-URLs und Lizenz-URLs müssen mit 'https://' beginnen.
 *   Interne/unsichere Protokolle ('file://', 'content://', 'javascript:', 'data:', 'http://') werden abgelehnt.
 * - Prüfsummen: Falls angegeben, muss 'checksum' ein gültiger 64-Zeichen Hex-String (SHA-256) sein.
 * - Eindeutige Bild-IDs: Jedes Bild einer Band muss eine eindeutige 'imageId' besitzen.
 * - Ungeklärte Lizenzen: Fehlt eine Lizenz oder Namensnennung, wird das Bild als 'unapprovedImage'
 *   mit einer Warnung erfasst. Es wird nicht durch erfundene Angaben ersetzt und bricht die Banddaten nicht ab.
 */
object MediaValidator {

    private val HEX_64_REGEX = Regex("^[a-fA-F0-9]{64}$")

    fun isSecureUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val trimmed = url.trim().lowercase()
        return trimmed.startsWith("https://")
    }

    fun isValidChecksum(checksum: String?): Boolean {
        if (checksum.isNullOrBlank()) return true
        return HEX_64_REGEX.matches(checksum.trim())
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
            errors.add("Band '$bandId', Bild '${image.imageId}': Unzulässige oder unsichere Bild-URL '${image.url}' (Ausschließlich HTTPS erlaubt).")
        }

        if (!image.sourceUrl.isNullOrBlank() && !isSecureUrl(image.sourceUrl)) {
            errors.add("Band '$bandId', Bild '${image.imageId}': Unsichere Quell-URL '${image.sourceUrl}'.")
        }

        if (image.license?.url != null && image.license.url.isNotBlank() && !isSecureUrl(image.license.url)) {
            errors.add("Band '$bandId', Bild '${image.imageId}': Unsichere Lizenz-URL '${image.license.url}'.")
        }

        if (!image.checksum.isNullOrBlank() && !isValidChecksum(image.checksum)) {
            errors.add("Band '$bandId', Bild '${image.imageId}': Ungültiges SHA-256-Prüfsummenformat '${image.checksum}'.")
        }

        if (image.license == null || image.license.licenseName.isBlank()) {
            warnings.add("Band '$bandId', Bild '${image.imageId}': Keine vollständigen Lizenzinformationen angegeben (Status: Ungeklärt / Vorbehalt).")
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
                if (img.license != null && img.license.licenseName.isNotBlank()) {
                    approvedImages.add(img)
                } else {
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
}

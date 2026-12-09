package com.rhz2026bandplaner.data

import java.security.MessageDigest

enum class CacheStatus {
    NOT_CACHED,
    CACHED_VALID,
    EXPIRED,
    CORRUPTED,
    OFFLINE_FALLBACK
}

data class ImageCacheEntry(
    val bandId: String,
    val imageId: String,
    val sourceUrl: String,
    val contentChecksum: String? = null,
    val localCacheKey: String,
    val fileSizeBytes: Long = 0L,
    val lastFetchedAtEpochMilli: Long = 0L,
    val availabilityStatus: CacheStatus = CacheStatus.NOT_CACHED,
)

/**
 * UI-unabhängiger Generator für sichere, kollisionsfreie Offline-Cache-Schlüssel.
 *
 * Eigenschaften:
 * - Der Hash wird aus einer eindeutigen, nicht mehrdeutigen NUL-Trennzeichen-Kombination der ursprünglichen Eingabewerte
 *   (bandId, imageId, sourceUrl, contentChecksum) ohne unzulässige Vereinheitlichung der Groß/Kleinschreibung berechnet.
 * - Dadurch erzeugen selbst ähnlich klingende IDs wie 'band_a-b' vs 'band_a_b' oder 'Band_A' vs 'band_a' garantiert unterschiedliche Schlüssel.
 * - Längenbegrenzung der Namenspräfixe schützt das Dateisystem vor Überläufen bei extrem langen IDs.
 * - Hinweis zu Inhaltsänderungen: Wenn 'contentChecksum' null ist, können Veränderungen des Bildinhalts bei unveränderter
 *   Quell-URL erst durch einen späteren HTTP-Abruf erkannt werden.
 */
object ImageCacheKeyGenerator {

    private fun computeSha256Hex(payload: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(payload.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder()
        for (b in hash) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    fun generateCacheKey(
        bandId: String,
        imageId: String,
        sourceUrl: String,
        contentChecksum: String? = null,
    ): String {
        require(bandId.isNotBlank()) { "bandId darf nicht leer sein." }
        require(imageId.isNotBlank()) { "imageId darf nicht leer sein." }
        require(MediaValidator.isSecureUrl(sourceUrl)) { "Unsichere oder ungültige Quell-URL: '$sourceUrl'" }
        require(MediaValidator.isValidChecksum(contentChecksum)) { "Ungültiges SHA-256-Prüfsummenformat: '$contentChecksum'" }

        // Eindeutige, längencodierte String-Kombination mit NUL-Trennzeichen
        val cleanChecksum = contentChecksum?.trim()?.lowercase() ?: ""
        val payload = "${bandId.length}:$bandId\u0000${imageId.length}:$imageId\u0000${sourceUrl.length}:$sourceUrl\u0000${cleanChecksum.length}:$cleanChecksum"
        val fullSha256 = computeSha256Hex(payload)

        // Dateisystemtauglicher Präfix und vollständiger 64-stelliger SHA-256-Hash
        val cleanBand = bandId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(20)
        val cleanImage = imageId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(20)

        return "cache_${cleanBand}_${cleanImage}_$fullSha256"
    }

    fun createCacheEntry(
        bandId: String,
        imageId: String,
        sourceUrl: String,
        contentChecksum: String? = null,
        fileSizeBytes: Long = 0L,
        lastFetchedAtEpochMilli: Long = 0L,
        availabilityStatus: CacheStatus = CacheStatus.NOT_CACHED,
    ): ImageCacheEntry {
        val cacheKey = generateCacheKey(bandId, imageId, sourceUrl, contentChecksum)
        return ImageCacheEntry(
            bandId = bandId,
            imageId = imageId,
            sourceUrl = sourceUrl,
            contentChecksum = contentChecksum,
            localCacheKey = cacheKey,
            fileSizeBytes = fileSizeBytes,
            lastFetchedAtEpochMilli = lastFetchedAtEpochMilli,
            availabilityStatus = availabilityStatus
        )
    }
}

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
 * - Generiert rein alphanumerische Cache-Schlüssel mit Unterstrichen ohne direkte externe Dateipfade.
 * - Die Cache-Identität beruht auf der Kombination aus Band-ID, Bild-ID, Quell-URL und Inhaltsprüfsumme.
 * - Bei verändertem Bildinhalt oder geänderter URL verändert sich der Schlüssel automatisch.
 */
object ImageCacheKeyGenerator {

    fun generateCacheKey(
        bandId: String,
        imageId: String,
        sourceUrl: String,
        contentChecksum: String? = null,
    ): String {
        val cleanBand = bandId.lowercase().replace(Regex("[^a-z0-9_]"), "_").trim('_')
        val cleanImage = imageId.lowercase().replace(Regex("[^a-z0-9_]"), "_").trim('_')

        val identityPayload = "$sourceUrl:${contentChecksum ?: ""}"
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(identityPayload.toByteArray(Charsets.UTF_8))

        val sb = StringBuilder()
        for (b in hashBytes) {
            sb.append(String.format("%02x", b))
        }
        val shortHash = sb.toString().take(16)

        return "cache_${cleanBand}_${cleanImage}_$shortHash"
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

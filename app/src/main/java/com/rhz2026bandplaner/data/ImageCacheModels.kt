package com.rhz2026bandplaner.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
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

        val cleanChecksum = contentChecksum?.trim()?.lowercase() ?: ""
        val payload = "${bandId.length}:$bandId\u0000${imageId.length}:$imageId\u0000${sourceUrl.length}:$sourceUrl\u0000${cleanChecksum.length}:$cleanChecksum"
        val fullSha256 = computeSha256Hex(payload)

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

/**
 * Begrenzter Offline-Bildcache mit LRU-Arbeitsspeicher (Byte-basiert), Abmessungs-Begrenzung, Dateigrößenbeschränkung und Gesamtgrößenlimit.
 */
object ImageCacheManager {
    const val MAX_MEMORY_BYTES = 10 * 1024 * 1024 // 10 MB Arbeitsspeicher-Limit
    const val MAX_SINGLE_FILE_BYTES = 2 * 1024 * 1024L // 2 MB Einzeldateilimit
    const val MAX_TOTAL_CACHE_BYTES = 10 * 1024 * 1024L // 10 MB Gesamt-Diskcache-Limit
    const val MAX_IMAGE_DIMENSION = 2048 // Maximale Kantenlänge in Pixeln

    private val memoryCache = object : LruCache<String, Bitmap>(MAX_MEMORY_BYTES) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int {
            return bitmap.byteCount
        }
    }

    fun getCachedBitmap(context: Context, cacheKey: String): Bitmap? {
        val cachedInMemory = memoryCache.get(cacheKey)
        if (cachedInMemory != null && !cachedInMemory.isRecycled) return cachedInMemory

        val cacheDir = File(context.cacheDir, "band_image_cache")
        val cacheFile = File(cacheDir, "$cacheKey.png")
        if (cacheFile.exists() && cacheFile.length() in 1..MAX_SINGLE_FILE_BYTES) {
            val bitmap = BitmapFactory.decodeFile(cacheFile.absolutePath)
            if (bitmap != null) {
                val boundedBmp = ensureMaxDimensions(bitmap)
                memoryCache.put(cacheKey, boundedBmp)
                return boundedBmp
            }
        }
        return null
    }

    fun ensureMaxDimensions(bitmap: Bitmap): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= MAX_IMAGE_DIMENSION && height <= MAX_IMAGE_DIMENSION) {
            return bitmap
        }
        val aspectRatio = width.toFloat() / height.toFloat()
        val targetWidth: Int
        val targetHeight: Int
        if (width > height) {
            targetWidth = MAX_IMAGE_DIMENSION
            targetHeight = (MAX_IMAGE_DIMENSION / aspectRatio).toInt().coerceAtLeast(1)
        } else {
            targetHeight = MAX_IMAGE_DIMENSION
            targetWidth = (MAX_IMAGE_DIMENSION * aspectRatio).toInt().coerceAtLeast(1)
        }
        return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }

    fun enforceCacheLimits(cacheDir: File) {
        if (!cacheDir.exists()) return
        val files = cacheDir.listFiles() ?: return
        var totalSize = files.sumOf { it.length() }

        if (totalSize > MAX_TOTAL_CACHE_BYTES) {
            val sortedFiles = files.sortedBy { it.lastModified() }
            for (f in sortedFiles) {
                if (totalSize <= MAX_TOTAL_CACHE_BYTES) break
                val size = f.length()
                if (f.delete()) {
                    totalSize -= size
                }
            }
        }
    }

    fun storeBitmapInCache(context: Context, cacheKey: String, rawBitmap: Bitmap): Boolean {
        val bitmap = ensureMaxDimensions(rawBitmap)
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
        val bytes = baos.toByteArray()

        if (bytes.size > MAX_SINGLE_FILE_BYTES) {
            return false // Einzeldateilimit überschritten
        }

        memoryCache.put(cacheKey, bitmap)
        val cacheDir = File(context.cacheDir, "band_image_cache")
        cacheDir.mkdirs()

        enforceCacheLimits(cacheDir)

        val cacheFile = File(cacheDir, "$cacheKey.png")
        return try {
            FileOutputStream(cacheFile).use { out ->
                out.write(bytes)
            }
            enforceCacheLimits(cacheDir)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun clearCacheForTesting(context: Context) {
        memoryCache.evictAll()
        val cacheDir = File(context.cacheDir, "band_image_cache")
        if (cacheDir.exists()) {
            cacheDir.deleteRecursively()
        }
    }

    fun getOrLoadBandImageBitmap(context: Context, band: FestivalBand): ImageBitmap? {
        val bandProfileId = band.bandId.ifBlank { band.id }

        // 1. Suche nach freigegebenen Bildern
        val approvedImg = band.images.find { MediaValidator.isLicenseInfoComplete(it.license) && it.isApproved }
        if (approvedImg != null && MediaValidator.isSecureUrl(approvedImg.url)) {
            val cacheKey = ImageCacheKeyGenerator.generateCacheKey(bandProfileId, approvedImg.imageId, approvedImg.url, approvedImg.checksum)
            val cachedBmp = getCachedBitmap(context, cacheKey)
            if (cachedBmp != null) return cachedBmp.asImageBitmap()
        }

        // 2. Prüfe auf isoliertes Testbild in der Archiv-Testvariante / Drawables
        val resName = "test_band_" + bandProfileId.replace("band_", "").replace("-", "_")
        val resId = context.resources.getIdentifier(resName, "drawable", context.packageName)
        if (resId != 0) {
            val cacheKey = "res_$resName"
            val cached = getCachedBitmap(context, cacheKey)
            if (cached != null) return cached.asImageBitmap()

            val bmp = BitmapFactory.decodeResource(context.resources, resId)
            if (bmp != null) {
                storeBitmapInCache(context, cacheKey, bmp)
                return bmp.asImageBitmap()
            }
        }

        return null
    }
}

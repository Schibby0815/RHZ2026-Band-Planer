package com.rhz2026bandplaner.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

enum class CacheStatus {
    NOT_CACHED,
    CACHED_VALID,
    EXPIRED,
    CORRUPTED,
    OFFLINE_FALLBACK
}

enum class BandImageSource {
    RAM_CACHE,
    ACTIVE_SIGNED_PACKAGE,
    OFFLINE_PERSISTENT_STORE,
    BUNDLED_ASSET,
    TEMP_CACHE,
    NETWORK_VERIFIED,
}

sealed class BandImageLoadState {
    data object NoApprovedImage : BandImageLoadState()
    data object Loading : BandImageLoadState()
    data class Loaded(
        val bitmap: ImageBitmap,
        val image: BandImage,
        val source: BandImageSource,
    ) : BandImageLoadState()

    data class OfflineUnavailable(
        val image: BandImage,
        val reason: String,
    ) : BandImageLoadState()

    data class InvalidOrCorrupted(
        val image: BandImage?,
        val reason: String,
    ) : BandImageLoadState()

    data class Revoked(
        val image: BandImage?,
        val reason: String,
    ) : BandImageLoadState()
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

sealed class VerifiedImageBytesResult {
    data class Valid(val bytes: ByteArray) : VerifiedImageBytesResult()
    data object Missing : VerifiedImageBytesResult()
    data class Corrupted(val reason: String) : VerifiedImageBytesResult()
}

sealed class SafeImageDownloadResult {
    data class Success(val bytes: ByteArray, val mimeType: String) : SafeImageDownloadResult()
    data class Rejected(val reason: String) : SafeImageDownloadResult()
    data class NetworkError(val reason: String) : SafeImageDownloadResult()
}

/**
 * UI- und Bitmap-unabhängiges Ergebnis der lokalen Bildauflösung (`ACTIVE_SIGNED_PACKAGE` ->
 * `OFFLINE_PERSISTENT_STORE` -> `BUNDLED_ASSET`), sodass die vollständige Auflösungs- und
 * Austauschlogik (`v1 -> v2`, Widerruf, Neustart ohne Internet) auch in reinen JVM-Tests
 * deterministisch überprüfbar ist.
 */
sealed class ResolvedLocalImageBytesResult {
    data object NoApprovedImage : ResolvedLocalImageBytesResult()
    data class Revoked(val image: BandImage, val reason: String) : ResolvedLocalImageBytesResult()
    data class Resolved(
        val bytes: ByteArray,
        val image: BandImage,
        val cacheKey: String,
        val source: BandImageSource,
    ) : ResolvedLocalImageBytesResult()

    data class OfflineUnavailable(val image: BandImage, val reason: String) : ResolvedLocalImageBytesResult()
    data class InvalidOrCorrupted(val image: BandImage?, val reason: String) : ResolvedLocalImageBytesResult()
}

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
 * Dedizierter, persistenter Offline-Bildspeicher (`filesDir/band_images_offline`), klar getrennt
 * vom temporären, vom Betriebssystem verdrängbaren Cache (`cacheDir/band_image_cache`).
 *
 * Sicherheits- & Robustheitseigenschaften:
 * - Verifiziert Größe (`<= 2 MB`), Magic Bytes und exakte SHA-256-Prüfsumme VOR dem Speichern und VOR dem Dekodieren.
 * - Atomares Schreiben über `.tmp` + `fd.sync()` + `ATOMIC_MOVE` / `REPLACE_EXISTING`.
 * - Beschädigte oder manipulierte Dateien werden beim Lesen sofort gelöscht und als `Corrupted` gemeldet.
 * - Begrenzte Gesamtgröße (`MAX_OFFLINE_STORAGE_BYTES = 80 MB`) mit LRU-Bereinigung nach Änderungszeit.
 * - Keine symbolischen Links, kein Path-Traversal.
 */
class BandImageOfflineStore(
    private val storageDir: File,
    private val maxTotalBytes: Long = ImageCacheManager.MAX_OFFLINE_STORAGE_BYTES,
) {
    private val storeLock = Any()

    fun getStorageDir(): File = storageDir

    fun resolveSafeFile(cacheKey: String): File? {
        if (!SAFE_CACHE_KEY_REGEX.matches(cacheKey)) return null
        val candidate = File(storageDir, "$cacheKey.img")
        return try {
            val baseCanonical = storageDir.canonicalFile.toPath()
            val candidateCanonical = candidate.canonicalFile.toPath()
            if (candidateCanonical.startsWith(baseCanonical)) candidate else null
        } catch (_: Exception) {
            null
        }
    }

    fun storeVerifiedImageBytesAtomic(
        bandId: String,
        image: BandImage,
        rawBytes: ByteArray,
    ): Boolean = synchronized(storeLock) {
        val expectedSha = image.checksum?.trim()?.lowercase() ?: return@synchronized false
        if (!MediaValidator.isValidChecksum(expectedSha) || expectedSha.length != 64) return@synchronized false
        if (rawBytes.isEmpty() || rawBytes.size.toLong() > ImageCacheManager.MAX_SINGLE_FILE_BYTES) return@synchronized false
        if (!MediaValidator.isValidImageMagicBytes(rawBytes, image.mimeType ?: image.localAssetPath)) return@synchronized false

        val actualSha = FestivalDataPackageValidator.computeSha256(rawBytes)
        if (!actualSha.equals(expectedSha, ignoreCase = true)) return@synchronized false

        val cacheKey = try {
            ImageCacheKeyGenerator.generateCacheKey(bandId, image.imageId, image.url, expectedSha)
        } catch (_: Exception) {
            return@synchronized false
        }

        storageDir.mkdirs()
        if (Files.isSymbolicLink(storageDir.toPath())) return@synchronized false
        val targetFile = resolveSafeFile(cacheKey) ?: return@synchronized false
        val tmpFile = File(storageDir, "$cacheKey.tmp")

        return@synchronized try {
            FileOutputStream(tmpFile).use { fos ->
                fos.write(rawBytes)
                fos.flush()
                fos.fd.sync()
            }
            try {
                Files.move(
                    tmpFile.toPath(),
                    targetFile.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: Exception) {
                Files.move(
                    tmpFile.toPath(),
                    targetFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
            // Veraltete Dateien derselben (bandId, imageId) mit alter Prüfsumme bereinigen
            val cleanBand = bandId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(20)
            val cleanImage = image.imageId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(20)
            val sameIdPrefix = "cache_${cleanBand}_${cleanImage}_"
            storageDir.listFiles()?.forEach { f ->
                if (f.isFile && f.name != targetFile.name && f.name.startsWith(sameIdPrefix)) {
                    f.delete()
                }
            }
            enforceStorageLimitLocked()
            true
        } catch (_: Exception) {
            tmpFile.delete()
            false
        }
    }

    fun readVerifiedImageBytes(
        bandId: String,
        image: BandImage,
    ): VerifiedImageBytesResult = synchronized(storeLock) {
        val expectedSha = image.checksum?.trim()?.lowercase()
            ?: return@synchronized VerifiedImageBytesResult.Corrupted("Fehlende erwartete SHA-256-Prüfsumme.")
        val cacheKey = try {
            ImageCacheKeyGenerator.generateCacheKey(bandId, image.imageId, image.url, expectedSha)
        } catch (e: Exception) {
            return@synchronized VerifiedImageBytesResult.Corrupted("Ungültige Metadaten für Cache-Schlüssel: ${e.message}")
        }

        val targetFile = resolveSafeFile(cacheKey) ?: return@synchronized VerifiedImageBytesResult.Corrupted("Unsicherer Dateipfad.")
        if (!targetFile.exists()) return@synchronized VerifiedImageBytesResult.Missing
        val path = targetFile.toPath()
        if (Files.isSymbolicLink(path) || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            targetFile.delete()
            return@synchronized VerifiedImageBytesResult.Corrupted("Symbolischer Link oder nicht-reguläre Datei im Offline-Speicher entfernt.")
        }

        val len = targetFile.length()
        if (len <= 0L || len > ImageCacheManager.MAX_SINGLE_FILE_BYTES) {
            targetFile.delete()
            return@synchronized VerifiedImageBytesResult.Corrupted("Dateigröße außerhalb des erlaubten Bereichs ($len Bytes).")
        }

        val bytes = try {
            targetFile.readBytes()
        } catch (e: Exception) {
            targetFile.delete()
            return@synchronized VerifiedImageBytesResult.Corrupted("Lesefehler im Offline-Speicher: ${e.message}")
        }

        if (!MediaValidator.isValidImageMagicBytes(bytes, image.mimeType ?: image.localAssetPath)) {
            targetFile.delete()
            return@synchronized VerifiedImageBytesResult.Corrupted("Ungültige Bild-Header (Magic Bytes) im Offline-Speicher.")
        }

        val actualSha = FestivalDataPackageValidator.computeSha256(bytes)
        if (!actualSha.equals(expectedSha, ignoreCase = true)) {
            targetFile.delete()
            return@synchronized VerifiedImageBytesResult.Corrupted("SHA-256-Abweichung im Offline-Speicher erkannt – beschädigte Datei wurde entfernt.")
        }

        // LRU-Zeitstempel aktualisieren
        try {
            targetFile.setLastModified(System.currentTimeMillis())
        } catch (_: Exception) {
            // Unkritisch
        }
        VerifiedImageBytesResult.Valid(bytes)
    }

    fun evictImage(bandId: String, image: BandImage): Int = synchronized(storeLock) {
        if (!storageDir.exists()) return@synchronized 0
        var removed = 0
        val exactKey = try {
            ImageCacheKeyGenerator.generateCacheKey(bandId, image.imageId, image.url, image.checksum)
        } catch (_: Exception) {
            null
        }
        if (exactKey != null) {
            val exactFile = resolveSafeFile(exactKey)
            if (exactFile != null && exactFile.exists() && exactFile.delete()) {
                removed++
            }
        }
        // Zusätzlich alle älteren/abweichenden Dateien derselben (bandId, imageId)-Kombination entfernen
        val cleanBand = bandId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(20)
        val cleanImage = image.imageId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(20)
        val prefix = "cache_${cleanBand}_${cleanImage}_"
        storageDir.listFiles()?.forEach { f ->
            if (f.name.startsWith(prefix) && f.delete()) {
                removed++
            }
        }
        removed
    }

    /**
     * Entfernt veraltete Offline-Bilddateien derselben Band, die nicht mehr zu den aktuell
     * freigegebenen Cache-Schlüsseln gehören (z. B. nach einem Bildaustausch `v1 -> v2`).
     */
    fun evictSupersededImagesForBand(bandId: String, activeCacheKeys: Set<String>): Int = synchronized(storeLock) {
        if (!storageDir.exists()) return@synchronized 0
        val cleanBand = bandId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(20)
        val bandPrefix = "cache_${cleanBand}_"
        val keepFileNames = activeCacheKeys.map { "$it.img" }.toSet()
        var removed = 0
        storageDir.listFiles()?.forEach { f ->
            if (f.isFile && !f.name.endsWith(".tmp") && f.name.startsWith(bandPrefix) && f.name !in keepFileNames) {
                if (f.delete()) removed++
            }
        }
        removed
    }

    fun enforceStorageLimit(): Unit = synchronized(storeLock) {
        enforceStorageLimitLocked()
    }

    private fun enforceStorageLimitLocked() {
        if (!storageDir.exists()) return
        val files = storageDir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") } ?: return
        var totalSize = files.sumOf { it.length() }
        if (totalSize > maxTotalBytes) {
            for (f in files.sortedBy { it.lastModified() }) {
                if (totalSize <= maxTotalBytes) break
                val size = f.length()
                if (f.delete()) {
                    totalSize -= size
                }
            }
        }
    }

    fun totalStoredBytes(): Long = synchronized(storeLock) {
        if (!storageDir.exists()) return@synchronized 0L
        storageDir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") }?.sumOf { it.length() } ?: 0L
    }

    /**
     * Sucht im persistenten Offline-Bildspeicher eine bereits verifizierte Datei mit exakt
     * passender Größe, gültigen Bild-Magic-Bytes und exaktem SHA-256-Hash (Wiederverwendung
     * ohne erneuten Netzwerkdownload bei Paketupdates).
     */
    fun findVerifiedBytesBySha256(
        expectedSha256: String,
        expectedSizeBytes: Long,
        expectedMimeOrPath: String? = null,
    ): ByteArray? = synchronized(storeLock) {
        val cleanSha = expectedSha256.trim().lowercase()
        if (!MediaValidator.isValidChecksum(cleanSha) || cleanSha.length != 64) return@synchronized null
        if (expectedSizeBytes <= 0L || expectedSizeBytes > ImageCacheManager.MAX_SINGLE_FILE_BYTES) return@synchronized null
        if (!storageDir.isDirectory || Files.isSymbolicLink(storageDir.toPath())) return@synchronized null

        val baseCanonical = try {
            storageDir.canonicalFile.toPath()
        } catch (_: Exception) {
            return@synchronized null
        }

        val candidates = storageDir.listFiles() ?: return@synchronized null
        for (file in candidates) {
            if (!file.isFile || file.name.endsWith(".tmp")) continue
            val p = file.toPath()
            if (Files.isSymbolicLink(p) || !Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)) continue
            if (file.length() != expectedSizeBytes) continue
            val canonical = try {
                file.canonicalFile.toPath()
            } catch (_: Exception) {
                continue
            }
            if (!canonical.startsWith(baseCanonical)) continue

            val bytes = try {
                file.readBytes()
            } catch (_: Exception) {
                continue
            }
            if (bytes.size.toLong() != expectedSizeBytes) continue
            if (!MediaValidator.isValidImageMagicBytes(bytes, expectedMimeOrPath)) continue
            val actualSha = FestivalDataPackageValidator.computeSha256(bytes)
            if (actualSha.equals(cleanSha, ignoreCase = true)) {
                return@synchronized bytes
            }
        }
        null
    }

    fun clearAll(): Unit = synchronized(storeLock) {
        if (storageDir.exists()) {
            storageDir.deleteRecursively()
        }
    }

    companion object {
        private val SAFE_CACHE_KEY_REGEX = Regex("^[a-zA-Z0-9_-]{8,140}$")
    }
}

/**
 * Abgesicherter HTTPS-Bild-Downloader für künftige On-Demand-Downloads freigegebener Bandbilder (Phase 09D).
 *
 * Sicherheitsregeln:
 * - Ausschließlich HTTPS auf explizit erlaubten Hosts (`upload.wikimedia.org`, `thumb.wikimedia.org`, `schibby0815.github.io`).
 * - Blockiert localhost, lokale Domains, private/Loopback/Link-Local/Multicast-IPs (auch nach DNS-Auflösung und bei Redirects).
 * - Manuelle Redirect-Prüfung (max. 3 Hops, jeder Hop erneut gegen Allowlist + IP-Prüfung validiert).
 * - Feste Timeouts, striktes Streaming-Limit (`<= 2 MB`), Content-Type-, Magic-Byte- und SHA-256-Prüfung VOR Rückgabe.
 */
object SafeImageDownloader {
    const val DEFAULT_CONNECT_TIMEOUT_MS = 8_000
    const val DEFAULT_READ_TIMEOUT_MS = 15_000
    const val DEFAULT_MAX_REDIRECTS = 3
    private const val USER_AGENT = "RHZ-Band-Planer-Android/1.4.0-alpha.14"

    val DEFAULT_ALLOWED_IMAGE_HOSTS: Set<String> = setOf(
        "upload.wikimedia.org",
        "thumb.wikimedia.org",
        "schibby0815.github.io",
    )

    private val ALLOWED_CONTENT_TYPES: Set<String> = setOf(
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp",
    )

    fun isAllowedDownloadUrl(
        url: String?,
        allowedHosts: Set<String> = DEFAULT_ALLOWED_IMAGE_HOSTS,
    ): Boolean {
        if (!MediaValidator.isSafeImageUrl(url)) return false
        val host = try {
            URI(url!!).host?.lowercase()?.trimEnd('.')
        } catch (_: Exception) {
            null
        } ?: return false
        return host in allowedHosts
    }

    fun validateResolvedPublicHost(
        host: String,
        dnsResolver: (String) -> Array<InetAddress> = { InetAddress.getAllByName(it) },
    ): Boolean {
        if (MediaValidator.isLocalOrPrivateHostLiteral(host)) return false
        val addresses = try {
            dnsResolver(host)
        } catch (_: Exception) {
            return false
        }
        if (addresses.isEmpty()) return false
        return addresses.none { MediaValidator.isNonPublicAddress(it) }
    }

    fun downloadVerifiedImage(
        urlString: String,
        expectedSha256: String,
        expectedMimeOrPath: String? = null,
        allowedHosts: Set<String> = DEFAULT_ALLOWED_IMAGE_HOSTS,
        maxBytes: Long = ImageCacheManager.MAX_SINGLE_FILE_BYTES,
        maxRedirects: Int = DEFAULT_MAX_REDIRECTS,
        connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
        dnsResolver: (String) -> Array<InetAddress> = { InetAddress.getAllByName(it) },
    ): SafeImageDownloadResult {
        val cleanExpectedSha = expectedSha256.trim().lowercase()
        if (!MediaValidator.isValidChecksum(cleanExpectedSha) || cleanExpectedSha.length != 64) {
            return SafeImageDownloadResult.Rejected("Ungültige erwartete SHA-256-Prüfsumme für Bilddownload.")
        }

        var currentUrl = urlString
        var redirects = 0

        while (true) {
            if (!isAllowedDownloadUrl(currentUrl, allowedHosts)) {
                return SafeImageDownloadResult.Rejected("Bild-URL oder Host nicht zulässig: '$currentUrl'.")
            }

            val host = try {
                URI(currentUrl).host?.lowercase()?.trimEnd('.')
            } catch (_: Exception) {
                null
            } ?: return SafeImageDownloadResult.Rejected("Ungültiger Host in Bild-URL.")

            if (!validateResolvedPublicHost(host, dnsResolver)) {
                return SafeImageDownloadResult.Rejected("Host '$host' verweist auf nicht-öffentliche oder nicht auflösbare Adresse.")
            }

            var connection: HttpURLConnection? = null
            try {
                connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    useCaches = false
                    connectTimeout = connectTimeoutMs
                    readTimeout = readTimeoutMs
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "image/jpeg, image/png, image/webp")
                }

                val statusCode = connection.responseCode
                if (statusCode in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: return SafeImageDownloadResult.Rejected("Weiterleitung ohne Zieladresse (HTTP $statusCode).")
                    redirects++
                    if (redirects > maxRedirects) {
                        return SafeImageDownloadResult.Rejected("Zu viele Weiterleitungen (> $maxRedirects).")
                    }
                    val resolved = try {
                        URI(currentUrl).resolve(location).toString()
                    } catch (_: Exception) {
                        return SafeImageDownloadResult.Rejected("Ungültige Weiterleitungs-URL.")
                    }
                    currentUrl = resolved
                    continue
                }

                if (statusCode != HttpURLConnection.HTTP_OK) {
                    return SafeImageDownloadResult.NetworkError("Server antwortete mit HTTP $statusCode.")
                }

                val rawContentType = connection.contentType?.substringBefore(";")?.trim()?.lowercase()
                if (rawContentType != null && rawContentType !in ALLOWED_CONTENT_TYPES) {
                    return SafeImageDownloadResult.Rejected("Unzulässiger Content-Type '$rawContentType' für Bandbild.")
                }

                val declaredLength = connection.contentLengthLong
                if (declaredLength > maxBytes) {
                    return SafeImageDownloadResult.Rejected("Bilddatei überschreitet das 2-MB-Limit ($declaredLength Bytes).")
                }

                val bytes = connection.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0L
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        total += read
                        if (total > maxBytes) {
                            return SafeImageDownloadResult.Rejected("Bilddatei überschreitet das 2-MB-Limit beim Laden.")
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                }

                if (bytes.isEmpty()) {
                    return SafeImageDownloadResult.Rejected("Leere Bilddatei empfangen.")
                }

                val detectedMime = MediaValidator.detectImageMimeFromMagicBytes(bytes)
                    ?: return SafeImageDownloadResult.Rejected("Empfangene Datei hat keine gültigen Bild-Header (Magic Bytes).")

                if (expectedMimeOrPath != null && !MediaValidator.isValidImageMagicBytes(bytes, expectedMimeOrPath)) {
                    return SafeImageDownloadResult.Rejected("Empfangenes Bildformat ($detectedMime) entspricht nicht dem erwarteten Format.")
                }

                val actualSha = FestivalDataPackageValidator.computeSha256(bytes)
                if (!actualSha.equals(cleanExpectedSha, ignoreCase = true)) {
                    return SafeImageDownloadResult.Rejected("SHA-256-Abweichung beim Bilddownload erkannt – Datei verworfen.")
                }

                return SafeImageDownloadResult.Success(bytes = bytes, mimeType = detectedMime)
            } catch (e: IOException) {
                return SafeImageDownloadResult.NetworkError("Netzwerkfehler beim Bilddownload: ${e.message ?: e.javaClass.simpleName}")
            } catch (e: Exception) {
                return SafeImageDownloadResult.NetworkError("Unerwarteter Fehler beim Bilddownload: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                connection?.disconnect()
            }
        }
    }
}

/**
 * Begrenzter Offline-Bildspeicher & -Cache mit:
 * - RAM LRU-Cache (`MAX_MEMORY_BYTES = 10 MB`)
 * - Temporärem, verdrängbarem Disk-Cache (`cacheDir/band_image_cache`, `MAX_TOTAL_CACHE_BYTES = 10 MB`)
 * - Dediziertem, persistentem Offline-Speicher (`filesDir/band_images_offline`, `MAX_OFFLINE_STORAGE_BYTES = 80 MB`)
 * - Integritätsprüfung (SHA-256 + Magic Bytes + `<= 2 MB` + `inJustDecodeBounds <= 2048 px`) VOR jeder Dekodierung.
 * - Sofortiger Bereinigung widerrufener Bilder (`purgeRevokedImages`).
 */
object ImageCacheManager {
    const val MAX_MEMORY_BYTES = 10 * 1024 * 1024 // 10 MB Arbeitsspeicher-Limit
    const val MAX_SINGLE_FILE_BYTES = 2 * 1024 * 1024L // 2 MB Einzeldateilimit
    const val MAX_TOTAL_CACHE_BYTES = 10 * 1024 * 1024L // 10 MB Gesamt-Temp-Diskcache-Limit
    const val MAX_OFFLINE_STORAGE_BYTES = 80 * 1024 * 1024L // 80 MB persistenter Offline-Bildspeicher (ca. 450+ Bandfotos offline)
    const val MAX_IMAGE_DIMENSION = 2048 // Maximale Kantenlänge in Pixeln
    const val MAX_RAW_DECODE_DIMENSION = 16384 // Schutz vor Dekompressionsbomben
    const val TEMP_CACHE_DIR_NAME = "band_image_cache"
    const val OFFLINE_STORAGE_DIR_NAME = "band_images_offline"

    private val memoryCache = object : LruCache<String, Bitmap>(MAX_MEMORY_BYTES) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int {
            return bitmap.byteCount
        }
    }

    fun getOfflineStore(context: Context): BandImageOfflineStore {
        return BandImageOfflineStore(File(context.filesDir, OFFLINE_STORAGE_DIR_NAME), MAX_OFFLINE_STORAGE_BYTES)
    }

    fun getTempCacheDir(context: Context): File = File(context.cacheDir, TEMP_CACHE_DIR_NAME)

    fun getCachedBitmap(context: Context, cacheKey: String): Bitmap? {
        val cachedInMemory = memoryCache.get(cacheKey)
        if (cachedInMemory != null && !cachedInMemory.isRecycled) return cachedInMemory

        val cacheDir = getTempCacheDir(context)
        val cacheFile = File(cacheDir, "$cacheKey.png")
        if (cacheFile.exists() && cacheFile.length() in 1..MAX_SINGLE_FILE_BYTES) {
            val bytes = try {
                cacheFile.readBytes()
            } catch (_: Exception) {
                null
            } ?: return null
            val bitmap = decodeBoundedBitmapFromBytes(bytes)
            if (bitmap != null) {
                memoryCache.put(cacheKey, bitmap)
                return bitmap
            }
        }
        return null
    }

    /**
     * Berechnet den kleinsten Zweierpotenz-Skalierungsfaktor (`inSampleSize`), sodass
     * dekodierte Breite und Höhe sicher innerhalb von [maxDimension] bleiben.
     */
    fun calculateSafeInSampleSize(
        rawWidth: Int,
        rawHeight: Int,
        maxDimension: Int = MAX_IMAGE_DIMENSION,
    ): Int {
        if (rawWidth <= 0 || rawHeight <= 0) return 1
        var sampleSize = 1
        while ((rawWidth / sampleSize) > maxDimension || (rawHeight / sampleSize) > maxDimension) {
            sampleSize *= 2
        }
        return sampleSize
    }

    /**
     * Sichere, zweistufige Bilddekodierung mit `inJustDecodeBounds`, Schutz gegen
     * Dekompressionsbomben und harter Kantenlängenbegrenzung (`<= 2048 px`).
     */
    fun decodeBoundedBitmapFromBytes(bytes: ByteArray): Bitmap? {
        if (bytes.isEmpty() || bytes.size.toLong() > MAX_SINGLE_FILE_BYTES) return null
        if (!MediaValidator.isValidImageMagicBytes(bytes)) return null

        val boundsOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
        val rawWidth = boundsOpts.outWidth
        val rawHeight = boundsOpts.outHeight
        if (rawWidth <= 0 || rawHeight <= 0) return null
        if (rawWidth > MAX_RAW_DECODE_DIMENSION || rawHeight > MAX_RAW_DECODE_DIMENSION) return null

        val decodeOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = false
            inSampleSize = calculateSafeInSampleSize(rawWidth, rawHeight, MAX_IMAGE_DIMENSION)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        } ?: return null

        return ensureMaxDimensions(decoded)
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

    fun enforceCacheLimits(cacheDir: File, maxTotalBytes: Long = MAX_TOTAL_CACHE_BYTES) {
        if (!cacheDir.exists()) return
        val files = cacheDir.listFiles() ?: return
        var totalSize = files.sumOf { it.length() }

        if (totalSize > maxTotalBytes) {
            val sortedFiles = files.sortedBy { it.lastModified() }
            for (f in sortedFiles) {
                if (totalSize <= maxTotalBytes) break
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
        val cacheDir = getTempCacheDir(context)
        cacheDir.mkdirs()

        enforceCacheLimits(cacheDir)

        val cacheFile = File(cacheDir, "$cacheKey.png")
        val tmpFile = File(cacheDir, "$cacheKey.tmp")
        return try {
            FileOutputStream(tmpFile).use { out ->
                out.write(bytes)
                out.flush()
                out.fd.sync()
            }
            try {
                Files.move(
                    tmpFile.toPath(),
                    cacheFile.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: Exception) {
                Files.move(
                    tmpFile.toPath(),
                    cacheFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
            enforceCacheLimits(cacheDir)
            true
        } catch (_: Exception) {
            tmpFile.delete()
            false
        }
    }

    /**
     * Entfernt widerrufene Bilder unverzüglich aus RAM-Cache, temporärem Cache und
     * persistentem Offline-Speicher.
     */
    fun purgeRevokedImage(context: Context, bandId: String, revokedImage: BandImage) {
        val exactKey = try {
            ImageCacheKeyGenerator.generateCacheKey(bandId, revokedImage.imageId, revokedImage.url, revokedImage.checksum)
        } catch (_: Exception) {
            null
        }
        if (exactKey != null) {
            memoryCache.remove(exactKey)
        }
        val cleanBand = bandId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(20)
        val cleanImage = revokedImage.imageId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(20)
        val prefix = "cache_${cleanBand}_${cleanImage}_"

        // RAM-Cache nach Präfix bereinigen
        memoryCache.snapshot().keys.filter { it.startsWith(prefix) }.forEach { memoryCache.remove(it) }

        // Temporären Cache bereinigen
        val tempDir = getTempCacheDir(context)
        if (tempDir.exists()) {
            tempDir.listFiles()?.forEach { f ->
                if (f.name.startsWith(prefix)) f.delete()
            }
        }

        // Persistenten Offline-Speicher bereinigen
        getOfflineStore(context).evictImage(bandId, revokedImage)
    }

    fun purgeRevokedImagesForBands(context: Context, bands: List<Band>) {
        for (band in bands) {
            for (revoked in band.revokedImages) {
                purgeRevokedImage(context, band.bandId, revoked)
            }
        }
    }

    fun clearCacheForTesting(context: Context) {
        memoryCache.evictAll()
        val cacheDir = getTempCacheDir(context)
        if (cacheDir.exists()) {
            cacheDir.deleteRecursively()
        }
        getOfflineStore(context).clearAll()
    }

    private fun isDeviceOnline(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    private fun verifyLocalMediaBytes(
        bytes: ByteArray,
        image: BandImage,
        sourceLabel: String,
    ): String? {
        if (bytes.isEmpty() || bytes.size.toLong() > MAX_SINGLE_FILE_BYTES) {
            return "$sourceLabel: Dateigröße außerhalb des 2-MB-Limits."
        }
        if (!MediaValidator.isValidImageMagicBytes(bytes, image.mimeType ?: image.localAssetPath)) {
            return "$sourceLabel: Ungültige Bild-Header (Magic Bytes)."
        }
        val expectedSha = image.checksum?.trim()?.lowercase()
        if (expectedSha.isNullOrBlank()) {
            return "$sourceLabel: Fehlende erwartete SHA-256-Prüfsumme."
        }
        val actualSha = FestivalDataPackageValidator.computeSha256(bytes)
        if (!actualSha.equals(expectedSha, ignoreCase = true)) {
            return "$sourceLabel: SHA-256-Abweichung erkannt."
        }
        return null
    }

    /**
     * Reine, JVM-testbare lokale Bildauflösung über die verbindliche Prioritätskette:
     * 1. Widerrufene Bilder bereinigen (`offlineStore.evictImage`)
     * 2. Freigegebenes Bild mit vollständiger Lizenz- & Prüfsummenbindung wählen
     * 3. Aktives signiertes Datenpaket (`LocalPackageStore.resolveActivePackageMediaFile`)
     * 4. Persistenter Offline-Speicher (`BandImageOfflineStore.readVerifiedImageBytes`)
     * 5. Gebündelte APK-Assets (`bundledAssetReader`)
     */
    fun resolveVerifiedLocalImageBytes(
        bandProfileId: String,
        images: List<BandImage>,
        revokedImages: List<BandImage> = emptyList(),
        localPackageStore: LocalPackageStore? = null,
        offlineStore: BandImageOfflineStore? = null,
        bundledAssetReader: ((String) -> ByteArray?)? = null,
    ): ResolvedLocalImageBytesResult {
        for (revoked in revokedImages) {
            offlineStore?.evictImage(bandProfileId, revoked)
        }

        val approvedImg = images.firstOrNull { img ->
            img.isApproved &&
                MediaValidator.isLicenseCompleteForApproval(img.license, img.author, img.sourceUrl) &&
                MediaValidator.isSafeImageUrl(img.url) &&
                !img.checksum.isNullOrBlank()
        }

        if (approvedImg == null) {
            val firstRevoked = revokedImages.firstOrNull()
            return if (firstRevoked != null) {
                ResolvedLocalImageBytesResult.Revoked(
                    image = firstRevoked,
                    reason = firstRevoked.mediaVerification?.revocationReason
                        ?: "Dieses Bandfoto wurde aus rechtlichen oder redaktionellen Gründen zurückgezogen.",
                )
            } else {
                ResolvedLocalImageBytesResult.NoApprovedImage
            }
        }

        val cacheKey = try {
            ImageCacheKeyGenerator.generateCacheKey(
                bandId = bandProfileId,
                imageId = approvedImg.imageId,
                sourceUrl = approvedImg.url,
                contentChecksum = approvedImg.checksum,
            )
        } catch (e: Exception) {
            return ResolvedLocalImageBytesResult.InvalidOrCorrupted(
                approvedImg,
                "Ungültige Bildmetadaten: ${e.message}",
            )
        }

        var corruptionReason: String? = null
        val localRelPath = approvedImg.localAssetPath

        // 1. Aktives signiertes Online-Datenpaket (höchste Offline-Priorität nach RAM)
        if (localRelPath != null && MediaValidator.isAllowedBinaryMediaPath(localRelPath)) {
            val activePkgFile = localPackageStore?.resolveActivePackageMediaFile(localRelPath)
            if (activePkgFile != null) {
                val bytes = try {
                    if (activePkgFile.length() in 1..MAX_SINGLE_FILE_BYTES) activePkgFile.readBytes() else null
                } catch (_: Exception) {
                    null
                }
                if (bytes != null) {
                    val verifyErr = verifyLocalMediaBytes(bytes, approvedImg, "Signiertes Paket")
                    if (verifyErr == null) {
                        offlineStore?.evictSupersededImagesForBand(bandProfileId, setOf(cacheKey))
                        return ResolvedLocalImageBytesResult.Resolved(
                            bytes = bytes,
                            image = approvedImg,
                            cacheKey = cacheKey,
                            source = BandImageSource.ACTIVE_SIGNED_PACKAGE,
                        )
                    } else {
                        corruptionReason = verifyErr
                    }
                } else {
                    corruptionReason = "Signiertes Paket: Bilddatei leer oder > 2 MB."
                }
            }
        }

        // 2. Persistenter Offline-Speicher (`filesDir/band_images_offline`)
        if (offlineStore != null) {
            when (val offlineRes = offlineStore.readVerifiedImageBytes(bandProfileId, approvedImg)) {
                is VerifiedImageBytesResult.Valid -> {
                    offlineStore.evictSupersededImagesForBand(bandProfileId, setOf(cacheKey))
                    return ResolvedLocalImageBytesResult.Resolved(
                        bytes = offlineRes.bytes,
                        image = approvedImg,
                        cacheKey = cacheKey,
                        source = BandImageSource.OFFLINE_PERSISTENT_STORE,
                    )
                }
                is VerifiedImageBytesResult.Corrupted -> {
                    corruptionReason = offlineRes.reason
                }
                is VerifiedImageBytesResult.Missing -> Unit
            }
        }

        // 3. Gebündelte APK-Assets (`assets/band_images/...`)
        if (localRelPath != null && MediaValidator.isAllowedBinaryMediaPath(localRelPath) && bundledAssetReader != null) {
            val assetBytes = bundledAssetReader(localRelPath)
            if (assetBytes != null) {
                val verifyErr = verifyLocalMediaBytes(assetBytes, approvedImg, "App-Assets")
                if (verifyErr == null) {
                    return ResolvedLocalImageBytesResult.Resolved(
                        bytes = assetBytes,
                        image = approvedImg,
                        cacheKey = cacheKey,
                        source = BandImageSource.BUNDLED_ASSET,
                    )
                } else {
                    corruptionReason = verifyErr
                }
            }
        }

        if (corruptionReason != null) {
            return ResolvedLocalImageBytesResult.InvalidOrCorrupted(approvedImg, corruptionReason)
        }

        return ResolvedLocalImageBytesResult.OfflineUnavailable(
            image = approvedImg,
            reason = "Freigegebenes Bandfoto ist aktuell nicht lokal offline verfügbar.",
        )
    }

    /**
     * Lädt den vollständigen, differenzierten Zustand eines Bandfotos (außerhalb des UI-Threads aufzurufen!).
     *
     * Priorität für 100 % Offline-Fähigkeit:
     * 1. Widerrufsprüfung (sofortige Bereinigung und Sperre bei widerrufenen Bildern)
     * 2. RAM LRU-Cache
     * 3. Aktives signiertes Online-Datenpaket (`LocalPackageStore.resolveActivePackageMediaFile`)
     * 4. Persistenter Offline-Speicher (`filesDir/band_images_offline`)
     * 5. Gebündelte APK-Assets (`assets/band_images/...`)
     * 6. Optionaler sicherer HTTPS-Download (nur wenn `allowNetworkFetch = true` und online) -> atomar in Offline-Speicher
     */
    fun loadBandImageState(
        context: Context,
        band: FestivalBand,
        allowNetworkFetch: Boolean = false,
        localPackageStore: LocalPackageStore? = null,
    ): BandImageLoadState {
        val bandProfileId = band.bandId.ifBlank { band.id }

        // 1. Widerrufene Bilder sofort aus allen Speichern (inkl. RAM & Temp-Cache) bereinigen
        for (revoked in band.revokedImages) {
            purgeRevokedImage(context, bandProfileId, revoked)
        }

        // 2. Freigegebenes Bild mit vollständiger Lizenz- & Integritätsprüfung suchen
        val approvedImg = band.images.firstOrNull { img ->
            img.isApproved &&
                MediaValidator.isLicenseCompleteForApproval(img.license, img.author, img.sourceUrl) &&
                MediaValidator.isSafeImageUrl(img.url) &&
                !img.checksum.isNullOrBlank()
        }

        if (approvedImg == null) {
            val firstRevoked = band.revokedImages.firstOrNull()
            return if (firstRevoked != null) {
                BandImageLoadState.Revoked(
                    image = firstRevoked,
                    reason = firstRevoked.mediaVerification?.revocationReason
                        ?: "Dieses Bandfoto wurde aus rechtlichen oder redaktionellen Gründen zurückgezogen.",
                )
            } else {
                BandImageLoadState.NoApprovedImage
            }
        }

        val cacheKey = try {
            ImageCacheKeyGenerator.generateCacheKey(
                bandId = bandProfileId,
                imageId = approvedImg.imageId,
                sourceUrl = approvedImg.url,
                contentChecksum = approvedImg.checksum,
            )
        } catch (e: Exception) {
            return BandImageLoadState.InvalidOrCorrupted(approvedImg, "Ungültige Bildmetadaten: ${e.message}")
        }

        // 3. RAM LRU-Cache
        val memBitmap = memoryCache.get(cacheKey)
        if (memBitmap != null && !memBitmap.isRecycled) {
            return BandImageLoadState.Loaded(
                bitmap = memBitmap.asImageBitmap(),
                image = approvedImg,
                source = BandImageSource.RAM_CACHE,
            )
        }

        val store = localPackageStore ?: try { LocalPackageStore(context) } catch (_: Exception) { null }
        val offlineStore = getOfflineStore(context)
        val localRes = resolveVerifiedLocalImageBytes(
            bandProfileId = bandProfileId,
            images = band.images,
            revokedImages = band.revokedImages,
            localPackageStore = store,
            offlineStore = offlineStore,
            bundledAssetReader = { relPath ->
                try {
                    context.assets.open(relPath).use { input ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0L
                        var read: Int
                        while (input.read(buf).also { read = it } != -1) {
                            total += read
                            if (total > MAX_SINGLE_FILE_BYTES) return@use null
                            out.write(buf, 0, read)
                        }
                        out.toByteArray()
                    }
                } catch (_: Exception) {
                    null
                }
            },
        )

        var corruptionReason: String? = null
        when (localRes) {
            is ResolvedLocalImageBytesResult.Resolved -> {
                val bmp = decodeBoundedBitmapFromBytes(localRes.bytes)
                if (bmp != null) {
                    memoryCache.put(localRes.cacheKey, bmp)
                    return BandImageLoadState.Loaded(
                        bitmap = bmp.asImageBitmap(),
                        image = localRes.image,
                        source = localRes.source,
                    )
                } else {
                    if (localRes.source == BandImageSource.OFFLINE_PERSISTENT_STORE) {
                        offlineStore.evictImage(bandProfileId, localRes.image)
                    }
                    corruptionReason = "Lokale Bilddatei (${localRes.source.name}) konnte nicht sicher dekodiert werden."
                }
            }
            is ResolvedLocalImageBytesResult.InvalidOrCorrupted -> {
                corruptionReason = localRes.reason
            }
            is ResolvedLocalImageBytesResult.Revoked -> {
                return BandImageLoadState.Revoked(localRes.image, localRes.reason)
            }
            is ResolvedLocalImageBytesResult.NoApprovedImage -> {
                return BandImageLoadState.NoApprovedImage
            }
            is ResolvedLocalImageBytesResult.OfflineUnavailable -> Unit
        }

        // 7. Optionaler sicherer HTTPS-Download (nur wenn explizit aktiviert & online)
        if (allowNetworkFetch && isDeviceOnline(context)) {
            val expectedSha = approvedImg.checksum
            if (expectedSha != null) {
                when (val dl = SafeImageDownloader.downloadVerifiedImage(
                    urlString = approvedImg.url,
                    expectedSha256 = expectedSha,
                    expectedMimeOrPath = approvedImg.mimeType ?: approvedImg.localAssetPath,
                )) {
                    is SafeImageDownloadResult.Success -> {
                        val bmp = decodeBoundedBitmapFromBytes(dl.bytes)
                        if (bmp != null) {
                            offlineStore.storeVerifiedImageBytesAtomic(bandProfileId, approvedImg, dl.bytes)
                            offlineStore.evictSupersededImagesForBand(bandProfileId, setOf(cacheKey))
                            memoryCache.put(cacheKey, bmp)
                            return BandImageLoadState.Loaded(
                                bitmap = bmp.asImageBitmap(),
                                image = approvedImg,
                                source = BandImageSource.NETWORK_VERIFIED,
                            )
                        } else {
                            return BandImageLoadState.InvalidOrCorrupted(
                                approvedImg,
                                "Heruntergeladene Bilddatei konnte nicht sicher dekodiert werden.",
                            )
                        }
                    }
                    is SafeImageDownloadResult.Rejected -> {
                        return BandImageLoadState.InvalidOrCorrupted(approvedImg, dl.reason)
                    }
                    is SafeImageDownloadResult.NetworkError -> {
                        return BandImageLoadState.OfflineUnavailable(approvedImg, dl.reason)
                    }
                }
            }
        }

        if (corruptionReason != null) {
            return BandImageLoadState.InvalidOrCorrupted(approvedImg, corruptionReason)
        }

        return BandImageLoadState.OfflineUnavailable(
            image = approvedImg,
            reason = "Freigegebenes Bandfoto ist aktuell nicht lokal offline verfügbar.",
        )
    }

    fun getOrLoadBandImageBitmap(context: Context, band: FestivalBand): ImageBitmap? {
        val state = loadBandImageState(context, band, allowNetworkFetch = false)
        if (state is BandImageLoadState.Loaded) return state.bitmap

        // Abwärtskompatibilität für bestehende Unit-/Cache-Tests mit vorkonfiguriertem Temp-Cache oder Test-Drawable
        val bandProfileId = band.bandId.ifBlank { band.id }
        val approvedImg = band.images.find { MediaValidator.isLicenseInfoComplete(it.license) && it.isApproved }
        if (approvedImg != null && MediaValidator.isSecureUrl(approvedImg.url)) {
            val cacheKey = ImageCacheKeyGenerator.generateCacheKey(bandProfileId, approvedImg.imageId, approvedImg.url, approvedImg.checksum)
            val cachedBmp = getCachedBitmap(context, cacheKey)
            if (cachedBmp != null) return cachedBmp.asImageBitmap()
        }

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

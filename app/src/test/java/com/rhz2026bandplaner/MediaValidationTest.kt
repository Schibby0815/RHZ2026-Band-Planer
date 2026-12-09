package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.BandImage
import com.rhz2026bandplaner.data.CacheStatus
import com.rhz2026bandplaner.data.ImageCacheKeyGenerator
import com.rhz2026bandplaner.data.ImageType
import com.rhz2026bandplaner.data.LicenseInfo
import com.rhz2026bandplaner.data.MediaValidationResult
import com.rhz2026bandplaner.data.MediaValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaValidationTest {

    // 1. Gültige Logos und Fotos mit vollständigen Quellen
    @Test
    fun testMediaValidation_validLogosAndPhotosWithCompleteSources_succeeds() {
        val validLicense = LicenseInfo(
            licenseName = "Creative Commons Attribution 4.0",
            spdxId = "CC-BY-4.0",
            url = "https://creativecommons.org/licenses/by/4.0/",
            attributionText = "Photo by Test Author"
        )

        val logoImg = BandImage(
            imageId = "img_logo_1",
            imageType = ImageType.LOGO,
            url = "https://cdn.example.com/logo.png",
            caption = "Official Band Logo",
            author = "Designer",
            sourceUrl = "https://example.com/official",
            license = validLicense,
            checksum = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            isApproved = true
        )

        val photoImg = BandImage(
            imageId = "img_photo_1",
            imageType = ImageType.PHOTO,
            url = "https://cdn.example.com/photo.jpg",
            caption = "Live Performance 2026",
            author = "Photographer",
            sourceUrl = "https://example.com/live",
            license = validLicense,
            checksum = "f4ab888c43ff039e6f7dd413665c56e21e8cbde99f973946a21ab9f45c19a1f8",
            isApproved = true
        )

        val res = MediaValidator.validateBandImages(listOf(logoImg, photoImg), "band_heavysaurus")
        assertTrue("Gültige Medien müssen erfolgreich sein", res is MediaValidationResult.Success)
        val success = res as MediaValidationResult.Success
        assertEquals("Beide Bilder müssen genehmigt werden", 2, success.approvedImages.size)
        assertTrue("Keine ungeklärten Bilder erwartet", success.unapprovedImages.isEmpty())
    }

    // 2. Fehlende Lizenzinformationen
    @Test
    fun testMediaValidation_missingLicenseInformation_categorizedAsUnapprovedWithWarning() {
        val unapprovedImg = BandImage(
            imageId = "img_no_license_1",
            imageType = ImageType.PHOTO,
            url = "https://cdn.example.com/unverified.jpg",
            caption = "Unverified Photo",
            license = null // Keine Lizenz!
        )

        val res = MediaValidator.validateBandImages(listOf(unapprovedImg), "band_heavysaurus")
        assertTrue("Sollte nicht hart als Error scheitern, sondern als Success mit Unapproved gelten", res is MediaValidationResult.Success)
        val success = res as MediaValidationResult.Success
        assertEquals("Bild ohne Lizenz wird als unapproved erfasst", 1, success.unapprovedImages.size)
        assertTrue("Warnung muss fehlende Lizenz erwähnen", success.warnings.any { it.contains("Ungeklärte Lizenzen") })
    }

    // 3. Ungültige Medien-URLs
    @Test
    fun testMediaValidation_invalidMediaUrls_areRejected() {
        val testCases = listOf(
            "http://insecure.example.com/image.jpg", // Plain HTTP
            "file:///sdcard/image.jpg",               // File URL
            "content://media/external/images/1",      // Content URL
            "javascript:alert(1)",                    // JavaScript
            "data:image/png;base64,iVBORw0KGgoAAA..." // Data URL
        )

        for (invalidUrl in testCases) {
            val img = BandImage(
                imageId = "img_invalid_url",
                url = invalidUrl
            )
            val res = MediaValidator.validateBandImages(listOf(img), "band_test")
            assertTrue("Unsichere/ungültige URL '$invalidUrl' muss als Error abgelehnt werden", res is MediaValidationResult.Error)
            val err = res as MediaValidationResult.Error
            assertTrue("Fehlermeldung muss unsichere URL erwähnen", err.errors.any { it.contains("Unzulässige oder unsichere Bild-URL") })
        }
    }

    // 4. Ungültige Prüfsummen
    @Test
    fun testMediaValidation_invalidChecksum_isRejected() {
        val imgInvalidChecksum = BandImage(
            imageId = "img_bad_checksum",
            url = "https://cdn.example.com/image.jpg",
            checksum = "INVALID_HASH_123" // Nicht 64 Hex-Zeichen!
        )

        val res = MediaValidator.validateBandImages(listOf(imgInvalidChecksum), "band_test")
        assertTrue("Ungültige Prüfsumme muss abgelehnt werden", res is MediaValidationResult.Error)
        val err = res as MediaValidationResult.Error
        assertTrue("Sollte Prüfsummenfehler melden", err.errors.any { it.contains("Ungültiges SHA-256-Prüfsummenformat") })
    }

    // 5. Doppelte Bild-IDs
    @Test
    fun testMediaValidation_duplicateImageIds_areRejected() {
        val img1 = BandImage(imageId = "img_1", url = "https://cdn.example.com/1.jpg")
        val img2 = BandImage(imageId = "img_1", url = "https://cdn.example.com/2.jpg")

        val res = MediaValidator.validateBandImages(listOf(img1, img2), "band_test")
        assertTrue("Doppelte Bild-IDs müssen abgelehnt werden", res is MediaValidationResult.Error)
        val err = res as MediaValidationResult.Error
        assertTrue("Sollte doppelte Bild-ID melden", err.errors.any { it.contains("Doppelte Bild-ID") })
    }

    // 6. Sichere Cache-Schlüssel
    @Test
    fun testImageCacheKey_safeAndCollisionFreeFormat() {
        val key = ImageCacheKeyGenerator.generateCacheKey(
            bandId = "band_heavysaurus",
            imageId = "img_logo_1",
            sourceUrl = "https://cdn.example.com/logo.png",
            contentChecksum = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
        )

        assertTrue("Cache-Schlüssel muss mit 'cache_' beginnen", key.startsWith("cache_"))
        assertTrue("Cache-Schlüssel muss Band-ID enthalten", key.contains("band_heavysaurus"))
        assertTrue("Cache-Schlüssel muss Bild-ID enthalten", key.contains("img_logo_1"))
        assertTrue("Cache-Schlüssel darf nur sichere Zeichen enthalten", key.matches(Regex("^[a-z0-9_]+$")))
    }

    // 7. Aktualisierung der Cache-Identität bei verändertem Bildinhalt
    @Test
    fun testImageCacheKey_updatesWhenUrlOrChecksumChanges() {
        val key1 = ImageCacheKeyGenerator.generateCacheKey(
            bandId = "band_heavysaurus",
            imageId = "img_1",
            sourceUrl = "https://cdn.example.com/v1.png",
            contentChecksum = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
        )

        val key2 = ImageCacheKeyGenerator.generateCacheKey(
            bandId = "band_heavysaurus",
            imageId = "img_1",
            sourceUrl = "https://cdn.example.com/v2.png", // Geänderte URL!
            contentChecksum = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
        )

        val key3 = ImageCacheKeyGenerator.generateCacheKey(
            bandId = "band_heavysaurus",
            imageId = "img_1",
            sourceUrl = "https://cdn.example.com/v1.png",
            contentChecksum = "f4ab888c43ff039e6f7dd413665c56e21e8cbde99f973946a21ab9f45c19a1f8" // Geänderter Hash!
        )

        assertNotEquals("Geänderte URL muss neuen Cache-Schlüssel erzeugen", key1, key2)
        assertNotEquals("Geänderter Inhalts-Hash muss neuen Cache-Schlüssel erzeugen", key1, key3)
    }

    @Test
    fun testCreateCacheEntry_initializesWithCorrectStatusAndSize() {
        val entry = ImageCacheKeyGenerator.createCacheEntry(
            bandId = "band_test",
            imageId = "img_1",
            sourceUrl = "https://cdn.example.com/img.png",
            fileSizeBytes = 1024L,
            availabilityStatus = CacheStatus.NOT_CACHED
        )

        assertEquals("band_test", entry.bandId)
        assertEquals("img_1", entry.imageId)
        assertEquals(1024L, entry.fileSizeBytes)
        assertEquals(CacheStatus.NOT_CACHED, entry.availabilityStatus)
        assertTrue(entry.localCacheKey.startsWith("cache_band_test_img_1_"))
    }
}

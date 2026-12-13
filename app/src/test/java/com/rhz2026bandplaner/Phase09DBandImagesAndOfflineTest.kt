package com.rhz2026bandplaner

import androidx.compose.ui.geometry.Offset
import com.rhz2026bandplaner.data.BandImage
import com.rhz2026bandplaner.data.BandImageOfflineStore
import com.rhz2026bandplaner.data.BandImageSource
import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.ImageCacheManager
import com.rhz2026bandplaner.data.ImageType
import com.rhz2026bandplaner.data.JsonDataParserValidator
import com.rhz2026bandplaner.data.KeyStatus
import com.rhz2026bandplaner.data.LicenseInfo
import com.rhz2026bandplaner.data.LocalActivationResult
import com.rhz2026bandplaner.data.LocalPackageStore
import com.rhz2026bandplaner.data.MediaValidator
import com.rhz2026bandplaner.data.MediaVerification
import com.rhz2026bandplaner.data.OnlinePackageVerifier
import com.rhz2026bandplaner.data.PackageSecurityFloor
import com.rhz2026bandplaner.data.PackageValidationResult
import com.rhz2026bandplaner.data.ResolvedLocalImageBytesResult
import com.rhz2026bandplaner.data.SafeImageDownloader
import com.rhz2026bandplaner.data.SpotifyHelper
import com.rhz2026bandplaner.data.TrustedSigningKey
import com.rhz2026bandplaner.data.VerifiedImageBytesResult
import com.rhz2026bandplaner.data.VerifiedOnlinePackageResult
import com.rhz2026bandplaner.ui.FullscreenZoomMath
import com.rhz2026bandplaner.ui.FullscreenZoomTransform
import org.json.JSONArray
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.time.Instant

class Phase09DBandImagesAndOfflineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val trustedArchiveTestKeys = listOf(
        TrustedSigningKey("rhz-archivetest-ed25519-v1", "iZN5/Xv+oaY8krX9GxbiIRHhHbl8w9UNSBSjU9WEV0M=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v2", "z75ewwarT8/SieRyiycRSs1OL4TEtjZ/Paxe4XjEIz0=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v3", "FnFp9/KuyxW70aozKM45vNIsnxm9WzWhQcPcq6Qe3QE=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v4", "2jdpa1Ndc6K2f5oRhfouy42tCvIDj2tutbcq8YzMEiY=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v5", "1vOgsmr/C2TpLnfT9BZrdpk/FYzM3lBU1nezUZvewqQ=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v6", "QhYgq0++09TXkrtLC8PSrPL08Hc1TRpPtqLlT/As+eM=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v7", "xGH+DCcmWsSyLKCrB2wpG+u+3kovREgGuKBQL7V2VGM=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v8", "cY7fML672mgwdDLHobzSmm0WycJLGWyNelzr+1GUkH0=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v9", "ulGMeEGD6PcrfILp+oCwirS0grHmUzewXmOfNtTJ6S8=", "archive_test", KeyStatus.ACTIVE),
    )

    @Test
    fun test01_rawJsonIsApprovedTrueIsRejectedBySchemaAndParserNeverTrustsIt() {
        val mainAssetsDir = resolveAppFile("src/main/assets")
        val fileMap = loadDirectoryBytes(mainAssetsDir).toMutableMap()
        val bandsArr = JSONArray(String(fileMap["bands.json"]!!, Charsets.UTF_8))

        // Versuche isApproved=true direkt in das Roh-JSON einzuschmuggeln
        var injected = false
        for (i in 0 until bandsArr.length()) {
            val b = bandsArr.getJSONObject(i)
            val imgs = b.optJSONArray("images")
            if (imgs != null && imgs.length() > 0) {
                imgs.getJSONObject(0).put("isApproved", true)
                injected = true
                break
            }
        }
        assertTrue("Es muss mindestens ein Pilotbild in main/assets vorhanden sein", injected)

        val tamperedBandsJson = bandsArr.toString(2)
        var rejectedBySchema = false
        try {
            JsonDataParserValidator.parseStrictBands(tamperedBandsJson)
        } catch (_: Exception) {
            rejectedBySchema = true
        }
        assertTrue(
            "Strikte JSON-Schema-Validierung muss rohes isApproved=true ablehnen",
            rejectedBySchema,
        )

        // Gültiges Roh-JSON ohne isApproved-Feld muss beim reinen Parsen IMMER isApproved=false liefern
        val rawBands = JsonDataParserValidator.parseStrictBands(String(fileMap["bands.json"]!!, Charsets.UTF_8))
        assertTrue(
            "JsonDataParserValidator darf isApproved niemals eigenständig auf true setzen",
            rawBands.flatMap { it.images }.all { !it.isApproved },
        )
    }

    @Test
    fun test02_bundledMainAndArchiveAssetsPromoteVerifiedPilotPhotosWithExactApprovalParity() {
        val mainDir = resolveAppFile("src/main/assets")
        val mainMap = loadDirectoryBytes(mainDir)
        val mainRes = FestivalDataPackageValidator.validatePackageFiles(
            fileMap = mainMap,
            expectedManifestSha256 = FestivalDataPackageValidator.computeSha256(mainMap["manifest.json"]!!),
            expectedPackageChecksums = mainMap.mapValues { FestivalDataPackageValidator.computeSha256(it.value) },
        )
        assertTrue("main/assets muss gültig validieren: $mainRes", mainRes is PackageValidationResult.Success)
        val mainPkg = (mainRes as PackageValidationResult.Success)
        assertEquals(com.rhz2026bandplaner.generator.FestivalDataPackageGenerator.loadVerifiedBandImagesFromRegistry(setOf("bundled_main_and_archive")).keys, mainPkg.approvedImagesMap.keys)
        assertTrue("Keine unfreigegebenen Bilder in main/assets erwartet", mainPkg.unapprovedImagesMap.isEmpty())
        assertTrue("Keine ungültigen Bilder in main/assets erwartet", mainPkg.invalidImagesMap.isEmpty())
        assertTrue("Keine widerrufenen Bilder in main/assets erwartet", mainPkg.revokedImagesMap.isEmpty())
        assertTrue(mainPkg.approvedImagesMap.values.flatten().all { it.isApproved })
        assertNull("band_rauhbein bleibt wegen fehlender sicherer Lizenz ohne Bild", mainPkg.approvedImagesMap["band_rauhbein"])

        val archiveDir = resolveAppFile("src/archiveTest/assets")
        val archiveMap = loadDirectoryBytes(archiveDir)
        val archiveRes = FestivalDataPackageValidator.validatePackageFiles(
            fileMap = archiveMap,
            expectedManifestSha256 = FestivalDataPackageValidator.computeSha256(archiveMap["manifest.json"]!!),
            expectedPackageChecksums = archiveMap.mapValues { FestivalDataPackageValidator.computeSha256(it.value) },
        )
        assertTrue("archiveTest/assets muss gültig validieren: $archiveRes", archiveRes is PackageValidationResult.Success)
        val archivePkg = (archiveRes as PackageValidationResult.Success)
        assertEquals(com.rhz2026bandplaner.generator.FestivalDataPackageGenerator.loadVerifiedBandImagesFromRegistry(setOf("bundled_main_and_archive", "bundled_archive_only")).keys, archivePkg.approvedImagesMap.keys)
        assertTrue(archivePkg.unapprovedImagesMap.isEmpty())
        assertTrue(archivePkg.invalidImagesMap.isEmpty())

        // Jedes freigegebene Bild muss eine physische, prüfsummen- und magic-byte-konforme Datei im Paket haben
        for ((bandId, imgs) in archivePkg.approvedImagesMap) {
            for (img in imgs) {
                val localPath = img.localAssetPath
                assertNotNull("Pilotbild für $bandId benötigt localAssetPath", localPath)
                val rawBytes = archiveMap[localPath]
                assertNotNull("Binärdatei $localPath muss im Paket liegen", rawBytes)
                assertEquals(img.checksum, FestivalDataPackageValidator.computeSha256(rawBytes!!))
                assertTrue(MediaValidator.isValidImageMagicBytes(rawBytes, img.mimeType))
                assertTrue(img.mediaVerification!!.isValidVerifiedFor(bandId, img))
            }
        }
    }

    @Test
    fun test03_unapprovedAndTamperedAndIncompleteLicenseImagesAreSafelyIsolated() {
        val sampleJpeg = loadSampleJpegBytes()
        val sampleSha = FestivalDataPackageValidator.computeSha256(sampleJpeg)
        val validLicense = LicenseInfo(
            licenseName = "CC BY-SA 4.0",
            spdxId = "CC-BY-SA-4.0",
            url = "https://creativecommons.org/licenses/by-sa/4.0/",
            attributionText = "Foto: Max Mustermann, Lizenz: CC BY-SA 4.0, Quelle: Wikimedia Commons",
        )

        val baseImage = BandImage(
            imageId = "img_test_valid",
            imageType = ImageType.PHOTO,
            url = "https://upload.wikimedia.org/wikipedia/commons/test.jpg",
            title = "Testfoto",
            caption = "Testband live",
            author = "Max Mustermann",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Test.jpg",
            localAssetPath = "band_images/img_test_valid.jpg",
            checksum = sampleSha,
            mimeType = "image/jpeg",
            width = 960,
            height = 640,
            fileSizeBytes = sampleJpeg.size.toLong(),
            focalBiasY = 0.25f,
            license = validLicense,
            isApproved = false,
        )
        val realApprovalSha = MediaVerification.computeApprovalSha256("band_test", baseImage)
        val validVerified = baseImage.copy(
            mediaVerification = MediaVerification(
                status = MediaVerification.STATUS_VERIFIED,
                verifiedBandId = "band_test",
                verifiedImageId = "img_test_valid",
                verifiedSha256 = sampleSha,
                verifiedAt = "2027-05-12T12:00:00Z",
                approvalSha256 = realApprovalSha,
                sourceUrl = "https://commons.wikimedia.org/wiki/File:Test.jpg",
            )
        )

        // 1. Gültige Freigabe -> promoted zu isApproved = true
        val okRes = MediaValidator.validateBandImagesDetailed(
            bandId = "band_test",
            images = listOf(validVerified),
            packageFileMap = mapOf("band_images/img_test_valid.jpg" to sampleJpeg),
            promoteVerifiedEntries = true,
        )
        assertEquals(1, okRes.approvedImages.size)
        assertTrue(okRes.approvedImages.first().isApproved)

        // 2. Ohne mediaVerification -> in unapprovedImages isoliert
        val unapprovedRes = MediaValidator.validateBandImagesDetailed(
            bandId = "band_test",
            images = listOf(baseImage),
            packageFileMap = mapOf("band_images/img_test_valid.jpg" to sampleJpeg),
            promoteVerifiedEntries = true,
        )
        assertTrue(unapprovedRes.approvedImages.isEmpty())
        assertEquals(1, unapprovedRes.unapprovedImages.size)

        // 3. Manipulierter approvalSha256 / geänderter Autor -> in invalidImages isoliert
        val tamperedAuthor = validVerified.copy(author = "Unbekannter Manipulator")
        val tamperedRes = MediaValidator.validateBandImagesDetailed(
            bandId = "band_test",
            images = listOf(tamperedAuthor),
            packageFileMap = mapOf("band_images/img_test_valid.jpg" to sampleJpeg),
            promoteVerifiedEntries = true,
        )
        assertTrue(tamperedRes.approvedImages.isEmpty())
        assertEquals(1, tamperedRes.invalidImages.size)

        // 4. Fremde bandId in mediaVerification -> abgelehnt
        val wrongBandRes = MediaValidator.validateBandImagesDetailed(
            bandId = "band_other",
            images = listOf(validVerified),
            packageFileMap = mapOf("band_images/img_test_valid.jpg" to sampleJpeg),
            promoteVerifiedEntries = true,
        )
        assertTrue(wrongBandRes.approvedImages.isEmpty())
        assertEquals(1, wrongBandRes.invalidImages.size)

        // 5. Generisches "Attribution" (Rauhbein-Fall) -> abgelehnt
        val genericLicenseImg = baseImage.copy(
            license = validLicense.copy(licenseName = "Attribution"),
        )
        val genericApproval = MediaVerification.computeApprovalSha256("band_test", genericLicenseImg)
        val genericVerified = genericLicenseImg.copy(
            mediaVerification = MediaVerification(
                status = MediaVerification.STATUS_VERIFIED,
                verifiedBandId = "band_test",
                verifiedImageId = "img_test_valid",
                verifiedSha256 = sampleSha,
                verifiedAt = "2027-05-12T12:00:00Z",
                approvalSha256 = genericApproval,
                sourceUrl = "https://commons.wikimedia.org/wiki/File:Test.jpg",
            )
        )
        val genericRes = MediaValidator.validateBandImagesDetailed(
            bandId = "band_test",
            images = listOf(genericVerified),
            packageFileMap = mapOf("band_images/img_test_valid.jpg" to sampleJpeg),
            promoteVerifiedEntries = true,
        )
        assertTrue("Generisches 'Attribution' darf niemals freigegeben werden", genericRes.approvedImages.isEmpty())
        assertEquals(1, genericRes.invalidImages.size)
    }

    @Test
    fun test04_revocationBlocksImageAndEvictsOfflineStorageImmediately() {
        val sampleJpeg = loadSampleJpegBytes()
        val sampleSha = FestivalDataPackageValidator.computeSha256(sampleJpeg)
        val img = BandImage(
            imageId = "img_revocation_target",
            imageType = ImageType.PHOTO,
            url = "https://upload.wikimedia.org/wikipedia/commons/revoked.jpg",
            author = "Fotograf",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Revoked.jpg",
            checksum = sampleSha,
            mimeType = "image/jpeg",
            license = LicenseInfo(
                licenseName = "CC BY 4.0",
                spdxId = "CC-BY-4.0",
                url = "https://creativecommons.org/licenses/by/4.0/",
                attributionText = "Foto: Fotograf, CC BY 4.0",
            ),
            isApproved = false,
            mediaVerification = MediaVerification(
                status = MediaVerification.STATUS_REVOKED,
                verifiedBandId = "band_revoke_test",
                verifiedImageId = "img_revocation_target",
                verifiedSha256 = sampleSha,
                verifiedAt = "2027-05-10T10:00:00Z",
                approvalSha256 = "b".repeat(64),
                sourceUrl = "https://commons.wikimedia.org/wiki/File:Revoked.jpg",
                revokedAt = "2027-05-14T10:00:00Z",
                revocationReason = "Nachträglicher Lizenzwiderruf",
            ),
        )

        // 1. Offline-Store speichert zuvor gültiges Bild
        val storeDir = tempFolder.newFolder("offline_revoke_store")
        val offlineStore = BandImageOfflineStore(storeDir)
        assertTrue(offlineStore.storeVerifiedImageBytesAtomic("band_revoke_test", img, sampleJpeg))
        assertTrue(offlineStore.readVerifiedImageBytes("band_revoke_test", img) is VerifiedImageBytesResult.Valid)

        // 2. Validator erkennt REVOKED -> nie freigegeben, landet in revokedImages
        val valRes = MediaValidator.validateBandImagesDetailed(
            bandId = "band_revoke_test",
            images = listOf(img),
            promoteVerifiedEntries = true,
        )
        assertTrue(valRes.approvedImages.isEmpty())
        assertEquals(1, valRes.revokedImages.size)

        // 3. Eviction entfernt gespeicherte Offline-Datei sofort
        val removed = offlineStore.evictImage("band_revoke_test", img)
        assertTrue("Widerrufene Offline-Datei muss entfernt werden", removed >= 1)
        assertTrue(offlineStore.readVerifiedImageBytes("band_revoke_test", img) is VerifiedImageBytesResult.Missing)
    }

    @Test
    fun test05_offlineStoreEnforcesAtomicWriteSha256IntegrityCorruptAutoDeleteAndLruLimit() {
        val sampleJpeg = loadSampleJpegBytes()
        val sampleSha = FestivalDataPackageValidator.computeSha256(sampleJpeg)
        val img1 = BandImage(
            imageId = "img_store_1",
            imageType = ImageType.PHOTO,
            url = "https://upload.wikimedia.org/wikipedia/commons/store1.jpg",
            checksum = sampleSha,
            mimeType = "image/jpeg",
            license = LicenseInfo("CC BY 4.0", "CC-BY-4.0", "https://creativecommons.org/licenses/by/4.0/", "Foto A"),
            isApproved = true,
        )
        val storeDir = tempFolder.newFolder("offline_integrity_store")
        val store = BandImageOfflineStore(storeDir, maxTotalBytes = (sampleJpeg.size * 1.5).toLong())

        // Schreiben mit falscher Prüfsumme muss abgelehnt werden
        val wrongBytes = sampleJpeg.copyOf().also { it[it.lastIndex - 5] = (it[it.lastIndex - 5].toInt() xor 0xFF).toByte() }
        assertFalse("Schreiben manipulierter Bytes darf nicht gelingen", store.storeVerifiedImageBytesAtomic("band_a", img1, wrongBytes))

        // Gültiges Schreiben & Lesen
        assertTrue(store.storeVerifiedImageBytesAtomic("band_a", img1, sampleJpeg))
        val readOk = store.readVerifiedImageBytes("band_a", img1)
        assertTrue(readOk is VerifiedImageBytesResult.Valid)
        assertArrayEquals(sampleJpeg, (readOk as VerifiedImageBytesResult.Valid).bytes)

        // Datei nachträglich auf Datenträger korrumpieren -> Store erkennt Fehler und löscht sie selbstständig!
        val storedFiles = storeDir.listFiles()!!.filter { it.isFile && !it.name.endsWith(".tmp") }
        assertEquals(1, storedFiles.size)
        storedFiles.first().writeBytes(byteArrayOf(0x00, 0x01, 0x02, 0x03))
        val readCorrupt = store.readVerifiedImageBytes("band_a", img1)
        assertTrue("Beschädigte Datei muss als Corrupted erkannt werden", readCorrupt is VerifiedImageBytesResult.Corrupted)
        assertFalse("Beschädigte Datei muss automatisch gelöscht worden sein", storedFiles.first().exists())

        // LRU-Speicherlimit prüfen: 2. Datei verdrängt ältere 1. Datei
        assertTrue(store.storeVerifiedImageBytesAtomic("band_a", img1, sampleJpeg))
        val firstFile = storeDir.listFiles()!!.first { it.isFile }
        firstFile.setLastModified(System.currentTimeMillis() - 60_000L)

        val img2 = img1.copy(imageId = "img_store_2", url = "https://upload.wikimedia.org/wikipedia/commons/store2.jpg")
        assertTrue(store.storeVerifiedImageBytesAtomic("band_b", img2, sampleJpeg))
        assertTrue("Speicherlimit muss eingehalten bleiben", store.totalStoredBytes() <= (sampleJpeg.size * 1.5).toLong())
        assertTrue("Älteste Datei muss durch LRU verdrängt worden sein", store.readVerifiedImageBytes("band_a", img1) is VerifiedImageBytesResult.Missing)
        assertTrue("Neuere Datei muss erhalten bleiben", store.readVerifiedImageBytes("band_b", img2) is VerifiedImageBytesResult.Valid)
    }

    @Test
    fun test06_safeDownsamplingAndSafeImageDownloaderSsrfAndAllowlistGuards() {
        // 1. Safe inSampleSize (immer >= 1, Zweierpotenz, begrenzt auf <= 2048 px)
        assertEquals(1, ImageCacheManager.calculateSafeInSampleSize(960, 640, 2048))
        assertEquals(2, ImageCacheManager.calculateSafeInSampleSize(4000, 3000, 2048))
        assertEquals(4, ImageCacheManager.calculateSafeInSampleSize(8000, 6000, 2048))

        // 2. Allowlist & SSRF-Schutz in SafeImageDownloader
        assertTrue(SafeImageDownloader.isAllowedDownloadUrl("https://upload.wikimedia.org/wikipedia/commons/a.jpg"))
        assertTrue(SafeImageDownloader.isAllowedDownloadUrl("https://thumb.wikimedia.org/wikipedia/commons/thumb/a.jpg"))
        assertTrue(SafeImageDownloader.isAllowedDownloadUrl("https://schibby0815.github.io/rhz-data/img.jpg"))

        assertFalse(SafeImageDownloader.isAllowedDownloadUrl("http://upload.wikimedia.org/a.jpg"))
        assertFalse(SafeImageDownloader.isAllowedDownloadUrl("file:///etc/passwd"))
        assertFalse(SafeImageDownloader.isAllowedDownloadUrl("data:image/png;base64,AAAA"))
        assertFalse(SafeImageDownloader.isAllowedDownloadUrl("javascript:alert(1)"))
        assertFalse(SafeImageDownloader.isAllowedDownloadUrl("https://evil.example.com/a.jpg"))
        assertFalse(SafeImageDownloader.isAllowedDownloadUrl("https://localhost/a.jpg"))
        assertFalse(SafeImageDownloader.isAllowedDownloadUrl("https://127.0.0.1/a.jpg"))
        assertFalse(SafeImageDownloader.isAllowedDownloadUrl("https://10.0.0.1/a.jpg"))
        assertFalse(SafeImageDownloader.isAllowedDownloadUrl("https://192.168.1.10/a.jpg"))
        assertFalse(SafeImageDownloader.isAllowedDownloadUrl("https://[::1]/a.jpg"))

        // 3. DNS-Auflösung auf private IP (DNS-Rebinding-Schutz) wird blockiert
        assertFalse(
            SafeImageDownloader.validateResolvedPublicHost("upload.wikimedia.org") {
                arrayOf(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))
            }
        )
        assertFalse(
            SafeImageDownloader.validateResolvedPublicHost("upload.wikimedia.org") {
                arrayOf(InetAddress.getByAddress(byteArrayOf(10, 0, 0, 5)))
            }
        )
        assertTrue(
            SafeImageDownloader.validateResolvedPublicHost("upload.wikimedia.org") {
                arrayOf(InetAddress.getByAddress(byteArrayOf(91.toByte(), 198.toByte(), 174.toByte(), 208.toByte())))
            }
        )
    }

    @Test
    fun test07_signedArchiveTestPackageV9FullLifecycleActivationAndRollbackAndDowngradeProtection() {
        val v8Dir = resolveAppFile("src/archiveTest/resources/online_test_feed/v8_new_band_spotify")
        val v9Dir = resolveAppFile("src/archiveTest/resources/online_test_feed/v9_band_images")
        val v8Files = loadDirectoryBytes(v8Dir)
        val v9Files = loadDirectoryBytes(v9Dir)

        // 1. Paket #8 verifizieren als Basis
        val verifiedV8 = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = File(v8Dir, "package_index.json").readBytes(),
            signatureText = File(v8Dir, "package_index.json.sig").readText(Charsets.UTF_8),
            fileBytesMap = v8Files,
            trustedKeys = trustedArchiveTestKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 8,
        )
        assertTrue("Paket #8 muss gültig sein: $verifiedV8", verifiedV8 is VerifiedOnlinePackageResult.Valid)
        val validV8 = verifiedV8 as VerifiedOnlinePackageResult.Valid

        // 2. Paket #9 gegen Basis #8 verifizieren
        val verifiedV9 = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = File(v9Dir, "package_index.json").readBytes(),
            signatureText = File(v9Dir, "package_index.json.sig").readText(Charsets.UTF_8),
            fileBytesMap = v9Files,
            trustedKeys = trustedArchiveTestKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 9,
            currentYearFileHashes = mapOf(
                2025 to FestivalDataPackageValidator.computeSha256(v8Files["json/festival_2025.json"]!!),
                2026 to FestivalDataPackageValidator.computeSha256(v8Files["json/festival_2026.json"]!!),
            ),
            securityFloor = PackageSecurityFloor(
                highestAcceptedSequence = 8,
                highestAcceptedYearVersions = mapOf(2025 to 1, 2026 to 1, 2027 to 8),
            ),
        )
        assertTrue("Paket #9 (v9_band_images) muss gültig verifizieren: $verifiedV9", verifiedV9 is VerifiedOnlinePackageResult.Valid)
        val validV9 = verifiedV9 as VerifiedOnlinePackageResult.Valid
        val pkg9 = validV9.validatedPackage

        // 3. Fachliche Inhalte von #9 prüfen
        assertEquals(9, validV9.index.packageSequence)
        assertEquals("rhz-archivetest-ed25519-v8", validV9.index.keyId)
        assertEquals(12, pkg9.approvedImagesMap.size)
        assertEquals(1, pkg9.unapprovedImagesMap.size)
        assertTrue("band_dust_bolt muss als unfreigegebener Kandidat isoliert sein", pkg9.unapprovedImagesMap.containsKey("band_dust_bolt"))
        assertNull("band_dust_bolt darf nicht in approvedImagesMap stehen", pkg9.approvedImagesMap["band_dust_bolt"])
        assertNull("band_rauhbein bleibt ohne Bild", pkg9.approvedImagesMap["band_rauhbein"])

        // Sabaton: neu hinzugefügtes verifiziertes Foto + Phase 09C Spotify-Link weiter aktiv!
        val sabatonImg = pkg9.approvedImagesMap["band_sabaton"]?.singleOrNull()
        assertNotNull("Sabaton muss neues verifiziertes Foto in #9 haben", sabatonImg)
        assertEquals("img_sabaton_norway_2010", sabatonImg!!.imageId)
        assertTrue(sabatonImg.isApproved)
        val sabatonBand = pkg9.bands.first { it.bandId == "band_sabaton" }
        val spLink = SpotifyHelper.resolveSpotifyLink(
            bandId = sabatonBand.bandId,
            bandName = sabatonBand.name,
            spotifyId = sabatonBand.spotifyId,
            spotifyUrl = sabatonBand.spotifyUrl,
            packageVerification = sabatonBand.spotifyVerification,
            isFromTrustedPackage = true,
        )
        assertTrue("Phase 09C Spotify-Link für Sabaton muss auch in #9 aktiv bleiben", spLink.isVerified)

        // Accept: aktualisiertes Foto v2 mit neuer imageId & neuem SHA-256 gegenüber Bundled-Stand
        val acceptV9Img = pkg9.approvedImagesMap["band_accept"]?.singleOrNull()
        assertNotNull("Accept muss aktualisiertes Foto v2 in #9 haben", acceptV9Img)
        assertEquals("img_accept_wacken_2024_v2", acceptV9Img!!.imageId)
        val bundledAcceptImg = JSONArray(resolveAppFile("src/archiveTest/assets/bands.json").readText(Charsets.UTF_8))
            .let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) }.first { it.getString("bandId") == "band_accept" } }
            .getJSONArray("images").getJSONObject(0)
        assertNotEquals(bundledAcceptImg.getString("checksum"), acceptV9Img.checksum)

        // 4. Atomische Aktivierung in LocalPackageStore + resolveActivePackageMediaFile
        val storeRoot = tempFolder.newFolder("local_pkg_store_v9")
        val localStore = LocalPackageStore(storeRoot, trustedKeys = trustedArchiveTestKeys, expectedChannel = "archive_test")
        val actV8 = localStore.stageAndActivate(validV8, "2027-05-07T12:05:00Z")
        assertTrue("Aktivierung von #8 muss gelingen: $actV8", actV8 is LocalActivationResult.Activated)

        val actV9 = localStore.stageAndActivate(validV9, "2027-05-12T12:05:00Z")
        assertTrue("Aktivierung von #9 muss gelingen: $actV9", actV9 is LocalActivationResult.Activated)

        // Aktive Paket-Bilddatei auflösbar, Path-Traversal blockiert!
        val resolvedSabaton = localStore.resolveActivePackageMediaFile("band_images/img_sabaton_norway_2010.jpg")
        assertNotNull("Signiertes Bild aus aktivem Paket #9 muss lokal auflösbar sein", resolvedSabaton)
        assertTrue(resolvedSabaton!!.isFile)
        assertEquals(sabatonImg.checksum, FestivalDataPackageValidator.computeSha256(resolvedSabaton.readBytes()))
        assertNull(localStore.resolveActivePackageMediaFile("../manifest.json"))
        assertNull(localStore.resolveActivePackageMediaFile("manifest.json"))

        // 5. Downgrade von #9 zurück auf #8 muss von PackageSecurityFloor abgelehnt werden!
        val floorAfterV9 = localStore.readSecurityFloor()
        assertEquals(9, floorAfterV9.highestAcceptedSequence)
        val downgradeAttempt = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = File(v8Dir, "package_index.json").readBytes(),
            signatureText = File(v8Dir, "package_index.json.sig").readText(Charsets.UTF_8),
            fileBytesMap = v8Files,
            trustedKeys = trustedArchiveTestKeys,
            expectedChannel = "archive_test",
            minPackageSequence = floorAfterV9.highestAcceptedSequence + 1,
            securityFloor = floorAfterV9,
        )
        assertTrue("Downgrade von #9 auf #8 muss abgelehnt werden", downgradeAttempt is VerifiedOnlinePackageResult.Invalid)
    }

    @Test
    fun test08_allExistingSignedPackagesV1ThroughV9RemainUntouchedAndValid() {
        val packages = listOf(
            "v1_no_update" to 1,
            "v2_update_available" to 2,
            "v3_key_rotation" to 3,
            "v4_alarm_update" to 4,
            "v5_band_profiles" to 5,
            "v6_band_profiles_editorial" to 6,
            "v7_band_profiles_rauhbein" to 7,
            "v8_new_band_spotify" to 8,
            "v9_band_images" to 9,
        )
        for ((folder, seq) in packages) {
            val dir = resolveAppFile("src/archiveTest/resources/online_test_feed/$folder")
            val res = OnlinePackageVerifier.verifyCompletePackage(
                indexBytes = File(dir, "package_index.json").readBytes(),
                signatureText = File(dir, "package_index.json.sig").readText(Charsets.UTF_8),
                fileBytesMap = loadDirectoryBytes(dir),
                trustedKeys = trustedArchiveTestKeys,
                expectedChannel = "archive_test",
                minPackageSequence = seq,
            )
            assertTrue("Bestandspaket $folder (#$seq) muss unverändert gültig bleiben: $res", res is VerifiedOnlinePackageResult.Valid)
        }
    }

    @Test
    fun test09_fullscreenZoomMathPreventsOffscreenPanningAndClampsIndependentlyPerAxis() {
        // 1. Pixel-10-Hochformat-Viewport (1080x1900) mit Sabaton-Foto (960x720, 4:3)
        val vpW = 1080f
        val vpH = 1900f
        val imgW = 960f
        val imgH = 720f

        // Bei 1f passt das Bild vollständig -> maxPanBounds == (0, 0), zweifaches Hochwischen bewegt nichts
        assertEquals(Offset.Zero, FullscreenZoomMath.calculateMaxPanBounds(vpW, vpH, imgW, imgH, 1f))
        var state = FullscreenZoomMath.reset()
        repeat(2) {
            state = FullscreenZoomMath.applyTransformGesture(
                current = state,
                centroid = Offset(540f, 950f),
                pan = Offset(0f, -650f),
                zoomChange = 1f,
                viewportWidth = vpW,
                viewportHeight = vpH,
                imageWidth = imgW,
                imageHeight = imgH,
            )
        }
        assertEquals(1f, state.scale, 0.001f)
        assertEquals(Offset.Zero, state.offset)

        // 2. Bei 1.5x (fitted 1080x810 -> skaliert 1620x1215): X darf +-270f pannen, Y bleibt exakt 0f!
        val bounds15 = FullscreenZoomMath.calculateMaxPanBounds(vpW, vpH, imgW, imgH, 1.5f)
        assertEquals(270f, bounds15.x, 0.5f)
        assertEquals(0f, bounds15.y, 0.001f)

        // 3. Bei 3.0x (skaliert 3240x2430): X <= 1080f, Y <= 265f; extremes Wischen klemmt strikt
        val bounds30 = FullscreenZoomMath.calculateMaxPanBounds(vpW, vpH, imgW, imgH, 3.0f)
        assertEquals(1080f, bounds30.x, 0.5f)
        assertEquals(265f, bounds30.y, 0.5f)
        val pannedExtreme = FullscreenZoomMath.applyTransformGesture(
            current = FullscreenZoomTransform(scale = 3.0f, offset = Offset.Zero),
            centroid = Offset(540f, 950f),
            pan = Offset(-9999f, -9999f),
            zoomChange = 1f,
            viewportWidth = vpW,
            viewportHeight = vpH,
            imageWidth = imgW,
            imageHeight = imgH,
        )
        assertEquals(-1080f, pannedExtreme.offset.x, 0.5f)
        assertEquals(-265f, pannedExtreme.offset.y, 0.5f)

        // 4. Herauszoomen per `-`-Button klemmt Offset automatisch auf kleinere Grenzen nach
        val zoomedOutStep = FullscreenZoomMath.applyZoomButtonStep(
            current = pannedExtreme,
            deltaScale = -1.5f,
            viewportWidth = vpW,
            viewportHeight = vpH,
            imageWidth = imgW,
            imageHeight = imgH,
        )
        assertEquals(1.5f, zoomedOutStep.scale, 0.001f)
        assertTrue("X-Offset muss innerhalb [-270, 270] liegen", zoomedOutStep.offset.x in -270.5f..270.5f)
        assertEquals("Y-Offset muss bei 1.5x wieder exakt 0f sein", 0f, zoomedOutStep.offset.y, 0.001f)

        // 5. Weiteres Herauszoomen bis 1.0f zentriert vollständig auf Offset.Zero (kein < 1f)
        val backToFit = FullscreenZoomMath.applyZoomButtonStep(
            current = zoomedOutStep,
            deltaScale = -2.0f,
            viewportWidth = vpW,
            viewportHeight = vpH,
            imageWidth = imgW,
            imageHeight = imgH,
        )
        assertEquals(FullscreenZoomMath.MIN_SCALE, backToFit.scale, 0.001f)
        assertEquals(Offset.Zero, backToFit.offset)

        // 6. Hochformat-Foto (Feuerschwanz 960x1440) im Querformat-Viewport (2000x800): bei 2.0x X=0, Y=400
        val landBounds = FullscreenZoomMath.calculateMaxPanBounds(2000f, 800f, 960f, 1440f, 2.0f)
        assertEquals(0f, landBounds.x, 0.001f)
        assertEquals(400f, landBounds.y, 0.5f)

        // 7. Doppeltipp zoomt konfliktfrei 1f -> 2.5f mit geklemmtem Fokus und beim zweiten Mal sauber auf Reset
        val afterFirstDoubleTap = FullscreenZoomMath.toggleDoubleTapZoom(
            current = FullscreenZoomMath.reset(),
            tapPosition = Offset(900f, 500f),
            viewportWidth = vpW,
            viewportHeight = vpH,
            imageWidth = imgW,
            imageHeight = imgH,
        )
        assertEquals(FullscreenZoomMath.DOUBLE_TAP_ZOOM_SCALE, afterFirstDoubleTap.scale, 0.001f)
        val bounds25 = FullscreenZoomMath.calculateMaxPanBounds(vpW, vpH, imgW, imgH, 2.5f)
        assertTrue(afterFirstDoubleTap.offset.x in -bounds25.x..bounds25.x)
        assertTrue(afterFirstDoubleTap.offset.y in -bounds25.y..bounds25.y)

        val afterSecondDoubleTap = FullscreenZoomMath.toggleDoubleTapZoom(
            current = afterFirstDoubleTap,
            tapPosition = Offset(540f, 950f),
            viewportWidth = vpW,
            viewportHeight = vpH,
            imageWidth = imgW,
            imageHeight = imgH,
        )
        assertEquals(FullscreenZoomMath.reset(), afterSecondDoubleTap)

        // 8. Orientierungswechsel klemmt bestehenden Offset auf neuen Viewport
        val rotated = FullscreenZoomMath.reclampForViewport(
            current = pannedExtreme,
            viewportWidth = 1900f,
            viewportHeight = 1080f,
            imageWidth = imgW,
            imageHeight = imgH,
        )
        val rotBounds = FullscreenZoomMath.calculateMaxPanBounds(1900f, 1080f, imgW, imgH, rotated.scale)
        assertTrue(rotated.offset.x in -rotBounds.x..rotBounds.x)
        assertTrue(rotated.offset.y in -rotBounds.y..rotBounds.y)
    }

    @Test
    fun test10_cachedImageReplacementV1ToV2NeverFallsBackToV1AndPersistsAcrossColdRestartOffline() {
        val archiveAssetsDir = resolveAppFile("src/archiveTest/assets")
        val v10Dir = resolveAppFile("src/archiveTest/resources/online_test_feed/v10_band_images_verified_timestamps")
        val archiveFiles = loadDirectoryBytes(archiveAssetsDir)
        val v10Files = loadDirectoryBytes(v10Dir)

        // 1. Ausgangsstand: Accept v1 (gebündelt + im persistenten Offline-Speicher gecacht)
        val bundledVal = FestivalDataPackageValidator.validatePackageFiles(
            fileMap = archiveFiles,
            expectedManifestSha256 = FestivalDataPackageValidator.computeSha256(archiveFiles["manifest.json"]!!),
            expectedPackageChecksums = archiveFiles.mapValues { FestivalDataPackageValidator.computeSha256(it.value) },
        ) as PackageValidationResult.Success
        val acceptV1 = bundledVal.approvedImagesMap.getValue("band_accept").single()
        val v1Bytes = archiveFiles.getValue(acceptV1.localAssetPath!!)
        assertEquals("img_accept_wacken_2024_v1", acceptV1.imageId)

        val offlineDir = tempFolder.newFolder("offline_v1_to_v2_store")
        val pkgStoreRoot = tempFolder.newFolder("pkg_v1_to_v2_store")
        val offlineStore = BandImageOfflineStore(offlineDir)
        val localPackageStore = LocalPackageStore(
            rootDir = pkgStoreRoot,
            trustedKeys = trustedArchiveTestKeys,
            expectedChannel = "archive_test",
        )

        // v1 im persistenten Offline-Speicher cachen und auflösen
        assertTrue(offlineStore.storeVerifiedImageBytesAtomic("band_accept", acceptV1, v1Bytes))
        val resV1 = ImageCacheManager.resolveVerifiedLocalImageBytes(
            bandProfileId = "band_accept",
            images = listOf(acceptV1),
            localPackageStore = localPackageStore,
            offlineStore = offlineStore,
            bundledAssetReader = { rel -> archiveFiles[rel] },
        )
        assertTrue("v1 muss vor Update sauber aus Offline-Store geladen werden: $resV1", resV1 is ResolvedLocalImageBytesResult.Resolved)
        val resolvedV1 = resV1 as ResolvedLocalImageBytesResult.Resolved
        assertEquals("img_accept_wacken_2024_v1", resolvedV1.image.imageId)
        assertEquals(BandImageSource.OFFLINE_PERSISTENT_STORE, resolvedV1.source)
        assertArrayEquals(v1Bytes, resolvedV1.bytes)

        // 2. Update auf signiertes Paket #10 mit neuem freigegebenem Accept-Foto v2 (neue imageId + neue SHA-256)
        val verifiedV10 = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = File(v10Dir, "package_index.json").readBytes(),
            signatureText = File(v10Dir, "package_index.json.sig").readText(Charsets.UTF_8),
            fileBytesMap = v10Files,
            trustedKeys = trustedArchiveTestKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 10,
        ) as VerifiedOnlinePackageResult.Valid
        val actV10 = localPackageStore.stageAndActivate(verifiedV10, "2027-05-13T12:05:00Z")
        assertTrue("Aktivierung von #10 muss gelingen: $actV10", actV10 is LocalActivationResult.Activated)

        val acceptV2 = verifiedV10.validatedPackage.approvedImagesMap.getValue("band_accept").single()
        val v2Bytes = v10Files.getValue(acceptV2.localAssetPath!!)
        assertEquals("img_accept_wacken_2024_v2", acceptV2.imageId)
        assertNotEquals(acceptV1.checksum, acceptV2.checksum)

        // Nach Update MUSS zuverlässig v2 geladen werden (niemals Fallback auf gecachtes v1!)
        val resV2 = ImageCacheManager.resolveVerifiedLocalImageBytes(
            bandProfileId = "band_accept",
            images = listOf(acceptV2),
            localPackageStore = localPackageStore,
            offlineStore = offlineStore,
            bundledAssetReader = { rel -> archiveFiles[rel] },
        )
        assertTrue("Nach Update muss v2 sauber aufgelöst werden: $resV2", resV2 is ResolvedLocalImageBytesResult.Resolved)
        val resolvedV2 = resV2 as ResolvedLocalImageBytesResult.Resolved
        assertEquals("img_accept_wacken_2024_v2", resolvedV2.image.imageId)
        assertEquals(BandImageSource.ACTIVE_SIGNED_PACKAGE, resolvedV2.source)
        assertEquals(acceptV2.checksum, FestivalDataPackageValidator.computeSha256(resolvedV2.bytes))
        assertArrayEquals(v2Bytes, resolvedV2.bytes)
        // Veraltete v1-Datei wurde zudem aus dem Offline-Store bereinigt
        assertTrue(
            "Veraltetes v1-Offline-Cache-Objekt darf nach v2-Auflösung nicht liegenbleiben",
            offlineStore.readVerifiedImageBytes("band_accept", acceptV1) is VerifiedImageBytesResult.Missing,
        )

        // 3. Simulierter Kaltstart ohne Internet (neue Store-Instanzen, kein bundledAssetReader, kein Netzwerk)
        val restartedPackageStore = LocalPackageStore(
            rootDir = pkgStoreRoot,
            trustedKeys = trustedArchiveTestKeys,
            expectedChannel = "archive_test",
        )
        val restartedOfflineStore = BandImageOfflineStore(offlineDir)
        val resAfterRestart = ImageCacheManager.resolveVerifiedLocalImageBytes(
            bandProfileId = "band_accept",
            images = listOf(acceptV2),
            localPackageStore = restartedPackageStore,
            offlineStore = restartedOfflineStore,
            bundledAssetReader = null,
        )
        assertTrue("v2 muss auch nach App-Neustart ohne Internet dauerhaft verfügbar bleiben: $resAfterRestart", resAfterRestart is ResolvedLocalImageBytesResult.Resolved)
        val resolvedAfterRestart = resAfterRestart as ResolvedLocalImageBytesResult.Resolved
        assertEquals("img_accept_wacken_2024_v2", resolvedAfterRestart.image.imageId)
        assertArrayEquals(v2Bytes, resolvedAfterRestart.bytes)

        // 4. Zusatzfall: Offline-Store-Austausch bei identischer imageId aber neuer SHA-256-Prüfsumme
        val sameIdOfflineDir = tempFolder.newFolder("offline_same_id_update_store")
        val sameIdStore = BandImageOfflineStore(sameIdOfflineDir)
        val sameIdV1 = acceptV1.copy(imageId = "img_accept_slot")
        val sameIdV2 = acceptV2.copy(imageId = "img_accept_slot", localAssetPath = null)
        assertTrue(sameIdStore.storeVerifiedImageBytesAtomic("band_accept", sameIdV1, v1Bytes))
        assertTrue(sameIdStore.storeVerifiedImageBytesAtomic("band_accept", sameIdV2, v2Bytes))
        assertTrue(
            "Alte Datei mit gleicher imageId und alter Prüfsumme muss beim Speichern von v2 ersetzt werden",
            sameIdStore.readVerifiedImageBytes("band_accept", sameIdV1) is VerifiedImageBytesResult.Missing,
        )
        val resSameIdV2 = ImageCacheManager.resolveVerifiedLocalImageBytes(
            bandProfileId = "band_accept",
            images = listOf(sameIdV2),
            localPackageStore = null,
            offlineStore = BandImageOfflineStore(sameIdOfflineDir), // Neustart-Instanz
            bundledAssetReader = null,
        )
        assertTrue(resSameIdV2 is ResolvedLocalImageBytesResult.Resolved)
        assertArrayEquals(v2Bytes, (resSameIdV2 as ResolvedLocalImageBytesResult.Resolved).bytes)
    }

    @Test
    fun test11_signedPackageV10VerifiesMonotonicallyAfterV9WithPlausibleUtcTimestamps() {
        val v9Dir = resolveAppFile("src/archiveTest/resources/online_test_feed/v9_band_images")
        val v10Dir = resolveAppFile("src/archiveTest/resources/online_test_feed/v10_band_images_verified_timestamps")
        val v9Files = loadDirectoryBytes(v9Dir)
        val v10Files = loadDirectoryBytes(v10Dir)

        val validV9 = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = File(v9Dir, "package_index.json").readBytes(),
            signatureText = File(v9Dir, "package_index.json.sig").readText(Charsets.UTF_8),
            fileBytesMap = v9Files,
            trustedKeys = trustedArchiveTestKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 9,
        ) as VerifiedOnlinePackageResult.Valid

        val verifiedV10 = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = File(v10Dir, "package_index.json").readBytes(),
            signatureText = File(v10Dir, "package_index.json.sig").readText(Charsets.UTF_8),
            fileBytesMap = v10Files,
            trustedKeys = trustedArchiveTestKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 10,
            currentYearFileHashes = mapOf(
                2025 to FestivalDataPackageValidator.computeSha256(v9Files["json/festival_2025.json"]!!),
                2026 to FestivalDataPackageValidator.computeSha256(v9Files["json/festival_2026.json"]!!),
            ),
            securityFloor = PackageSecurityFloor(
                highestAcceptedSequence = 9,
                highestAcceptedYearVersions = mapOf(2025 to 1, 2026 to 1, 2027 to 9),
            ),
        )
        assertTrue("Paket #10 (v10_band_images_verified_timestamps) muss gültig verifizieren: $verifiedV10", verifiedV10 is VerifiedOnlinePackageResult.Valid)
        val validV10 = verifiedV10 as VerifiedOnlinePackageResult.Valid
        assertEquals(10, validV10.index.packageSequence)
        assertEquals("rhz-archivetest-ed25519-v9", validV10.index.keyId)
        assertEquals(12, validV10.validatedPackage.approvedImagesMap.size)
        assertEquals(1, validV10.validatedPackage.unapprovedImagesMap.size)
        assertNull(validV10.validatedPackage.approvedImagesMap["band_rauhbein"])

        // Aktivierung #9 -> #10 und Downgrade-Schutz #10 -> #9
        val storeRoot = tempFolder.newFolder("local_pkg_store_v10")
        val localStore = LocalPackageStore(storeRoot, trustedKeys = trustedArchiveTestKeys, expectedChannel = "archive_test")
        assertTrue(localStore.stageAndActivate(validV9, "2027-05-12T12:05:00Z") is LocalActivationResult.Activated)
        assertTrue(localStore.stageAndActivate(validV10, "2027-05-13T12:05:00Z") is LocalActivationResult.Activated)

        val floorAfterV10 = localStore.readSecurityFloor()
        assertEquals(10, floorAfterV10.highestAcceptedSequence)
        val downgradeToV9 = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = File(v9Dir, "package_index.json").readBytes(),
            signatureText = File(v9Dir, "package_index.json.sig").readText(Charsets.UTF_8),
            fileBytesMap = v9Files,
            trustedKeys = trustedArchiveTestKeys,
            expectedChannel = "archive_test",
            minPackageSequence = floorAfterV10.highestAcceptedSequence + 1,
            securityFloor = floorAfterV10,
        )
        assertTrue("Downgrade von #10 auf #9 muss abgelehnt werden", downgradeToV9 is VerifiedOnlinePackageResult.Invalid)

        // Plausibilitätsprüfung aller verifiedAt-Zeitstempel in main/assets, archiveTest/assets und #10 (strikte UTC, nicht in Zukunft)
        val nowUpperBound = Instant.now().plusSeconds(300)
        val bandsFilesToAudit = listOf(
            "main/assets/bands.json" to resolveAppFile("src/main/assets/bands.json"),
            "archiveTest/assets/bands.json" to resolveAppFile("src/archiveTest/assets/bands.json"),
            "v10/bands.json" to File(v10Dir, "bands.json"),
        )
        for ((label, bandsFile) in bandsFilesToAudit) {
            val arr = JSONArray(bandsFile.readText(Charsets.UTF_8))
            var checked = 0
            for (i in 0 until arr.length()) {
                val imgs = arr.getJSONObject(i).optJSONArray("images") ?: continue
                for (j in 0 until imgs.length()) {
                    val mver = imgs.getJSONObject(j).optJSONObject("mediaVerification") ?: continue
                    val ts = mver.getString("verifiedAt")
                    assertTrue("$label: verifiedAt '$ts' muss auf 'Z' (UTC) enden", ts.endsWith("Z"))
                    val parsed = Instant.parse(ts)
                    assertFalse(
                        "$label: verifiedAt '$ts' darf nicht in der Zukunft liegen (Grenze: $nowUpperBound)",
                        parsed.isAfter(nowUpperBound),
                    )
                    checked++
                }
            }
            assertTrue("$label muss mindestens 8 verifizierte Bilder geprüft haben", checked >= 8)
        }
    }

    @Test
    fun fullscreenAttributionLine_alwaysIncludesPhotographerAndLicense() {
        // 1. Standardfall: vollständiger attributionText (SPDX-Bindestrich & Display-Leerzeichen) bleibt unverändert kompakt
        assertEquals(
            "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
            FullscreenZoomMath.formatAttributionLine(
                author = "Sven Mandel",
                licenseName = "CC BY-SA 4.0",
                attributionText = "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
                spdxId = "CC-BY-SA-4.0",
            ),
        )
        assertEquals(
            "Dark Apostrophe, CC BY 3.0, via Wikimedia Commons",
            FullscreenZoomMath.formatAttributionLine(
                author = "Dark Apostrophe",
                licenseName = "CC BY 3.0",
                attributionText = "Dark Apostrophe, CC BY 3.0, via Wikimedia Commons",
                spdxId = "CC-BY-3.0",
            ),
        )
        // 2. Unvollständiger attributionText ohne Lizenz -> Lizenz wird ergänzt
        assertEquals(
            "Dark Apostrophe · CC BY 3.0",
            FullscreenZoomMath.formatAttributionLine(
                author = "Dark Apostrophe",
                licenseName = "CC BY 3.0",
                attributionText = "Dark Apostrophe",
                spdxId = "CC-BY-3.0",
            ),
        )
        // 3. Unvollständiger attributionText mit gleichwertiger SPDX-Lizenz, aber ohne Autor -> nur Autor wird ergänzt
        assertEquals(
            "CC-BY-SA-4.0, via Wikimedia Commons · Sven Mandel",
            FullscreenZoomMath.formatAttributionLine(
                author = "Sven Mandel",
                licenseName = "CC BY-SA 4.0",
                attributionText = "CC-BY-SA-4.0, via Wikimedia Commons",
                spdxId = "CC-BY-SA-4.0",
            ),
        )
        // 4. Fehlender attributionText -> Fallback auf Fotograf + Lizenz
        assertEquals(
            "Steffen Prößdorf · CC BY-SA 4.0",
            FullscreenZoomMath.formatAttributionLine(
                author = "Steffen Prößdorf",
                licenseName = "CC BY-SA 4.0",
                attributionText = null,
                spdxId = "CC-BY-SA-4.0",
            ),
        )
        // 5. Fehlender Autor -> definierter Fallback "Unbekannt"
        assertEquals(
            "Unbekannt · CC0 1.0",
            FullscreenZoomMath.formatAttributionLine(
                author = " ",
                licenseName = "CC0 1.0",
                attributionText = "",
                spdxId = "CC0-1.0",
            ),
        )
    }

    @Test
    fun fullscreenAttributionLine_equivalentLicenseMatchingAndStrictDistinctness() {
        // Gleichwertige SPDX-/Anzeige-Schreibweisen (Trennzeichen '-', '_', Leerzeichen, Groß-/Kleinschreibung)
        // dürfen niemals zu doppelten Lizenzangaben führen – auch ohne übergebene spdxId.
        assertEquals(
            "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
            FullscreenZoomMath.formatAttributionLine(
                author = "Sven Mandel",
                licenseName = "CC BY-SA 4.0",
                attributionText = "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
            ),
        )
        assertEquals(
            "Fotograf, cc_by_sa_4.0, via Wikimedia Commons",
            FullscreenZoomMath.formatAttributionLine(
                author = "Fotograf",
                licenseName = "CC BY-SA 4.0",
                attributionText = "Fotograf, cc_by_sa_4.0, via Wikimedia Commons",
            ),
        )
        assertEquals(
            "Fotograf, CC-BY-3.0, via Wikimedia Commons",
            FullscreenZoomMath.formatAttributionLine(
                author = "Fotograf",
                licenseName = "CC BY 3.0",
                attributionText = "Fotograf, CC-BY-3.0, via Wikimedia Commons",
                spdxId = "CC-BY-3.0",
            ),
        )
        assertEquals(
            "Fotograf, CC0-1.0, via Wikimedia Commons",
            FullscreenZoomMath.formatAttributionLine(
                author = "Fotograf",
                licenseName = "CC0 1.0",
                attributionText = "Fotograf, CC0-1.0, via Wikimedia Commons",
                spdxId = "CC0-1.0",
            ),
        )
        assertEquals(
            "Fotograf / CC-BY-SA-4.0, via Wikimedia Commons",
            FullscreenZoomMath.formatAttributionLine(
                author = "Fotograf",
                licenseName = "CC BY-SA 4.0 International",
                attributionText = "Fotograf / CC-BY-SA-4.0, via Wikimedia Commons",
                spdxId = "CC-BY-SA-4.0",
            ),
        )

        // STRIKTE UNTERSCHEIDUNG: Unterschiedliche Versionen (3.0 vs. 4.0) dürfen NICHT als gleichwertig gelten!
        assertEquals(
            "Fotograf, CC-BY-3.0, via Wikimedia Commons · CC BY 4.0",
            FullscreenZoomMath.formatAttributionLine(
                author = "Fotograf",
                licenseName = "CC BY 4.0",
                attributionText = "Fotograf, CC-BY-3.0, via Wikimedia Commons",
                spdxId = "CC-BY-4.0",
            ),
        )
        // STRIKTE UNTERSCHEIDUNG: Unterschiedliche Bedingungen (CC BY 4.0 vs. CC BY-SA 4.0 / CC BY-NC 4.0)
        assertEquals(
            "Fotograf, CC-BY-4.0, via Wikimedia Commons · CC BY-SA 4.0",
            FullscreenZoomMath.formatAttributionLine(
                author = "Fotograf",
                licenseName = "CC BY-SA 4.0",
                attributionText = "Fotograf, CC-BY-4.0, via Wikimedia Commons",
                spdxId = "CC-BY-SA-4.0",
            ),
        )
        assertEquals(
            "Fotograf, CC-BY-SA-4.0, via Wikimedia Commons · CC BY 4.0",
            FullscreenZoomMath.formatAttributionLine(
                author = "Fotograf",
                licenseName = "CC BY 4.0",
                attributionText = "Fotograf, CC-BY-SA-4.0, via Wikimedia Commons",
                spdxId = "CC-BY-4.0",
            ),
        )
        assertEquals(
            "Fotograf, CC-BY-NC-4.0, via Wikimedia Commons · CC BY 4.0",
            FullscreenZoomMath.formatAttributionLine(
                author = "Fotograf",
                licenseName = "CC BY 4.0",
                attributionText = "Fotograf, CC-BY-NC-4.0, via Wikimedia Commons",
                spdxId = "CC-BY-4.0",
            ),
        )
        // STRIKTE UNTERSCHEIDUNG: Portierte Lizenz (3.0 DE) vs. unportiert (3.0) sowie CC0 ohne Version vs. CC0 1.0
        assertEquals(
            "Fotograf, CC BY-SA 3.0 DE, via Wikimedia Commons · CC BY-SA 3.0",
            FullscreenZoomMath.formatAttributionLine(
                author = "Fotograf",
                licenseName = "CC BY-SA 3.0",
                attributionText = "Fotograf, CC BY-SA 3.0 DE, via Wikimedia Commons",
                spdxId = "CC-BY-SA-3.0",
            ),
        )
        assertEquals(
            "Fotograf, CC0, via Wikimedia Commons · CC0 1.0",
            FullscreenZoomMath.formatAttributionLine(
                author = "Fotograf",
                licenseName = "CC0 1.0",
                attributionText = "Fotograf, CC0, via Wikimedia Commons",
                spdxId = "CC0-1.0",
            ),
        )
    }

    @Test
    fun fullscreenAttributionLine_allRealPilotAndPackageImagesRenderWithoutDuplicateLicenses() {
        // 1. Sämtliche 13 realen Pilotbilder aus docs/band_research/pilot_band_images.json prüfen
        val pilotFile = listOf(
            File("docs/band_research/pilot_band_images.json"),
            File("../docs/band_research/pilot_band_images.json"),
        ).firstOrNull { it.isFile }
            ?: throw AssertionError("docs/band_research/pilot_band_images.json nicht gefunden")

        val pilotRoot = org.json.JSONObject(pilotFile.readText(Charsets.UTF_8))
        val pilotEntries = pilotRoot.getJSONArray("pilotImages")
        assertEquals("Erwartet genau 13 reale Pilotbilder", 13, pilotEntries.length())

        for (i in 0 until pilotEntries.length()) {
            val entry = pilotEntries.getJSONObject(i)
            val imageId = entry.getString("imageId")
            val author = entry.getString("author")
            val lic = entry.getJSONObject("license")
            val licenseName = lic.getString("licenseName")
            val spdxId = lic.getString("spdxId")
            val attributionText = lic.getString("attributionText")

            val formatted = FullscreenZoomMath.formatAttributionLine(
                author = author,
                licenseName = licenseName,
                attributionText = attributionText,
                spdxId = spdxId,
            )
            assertEquals(
                "Pilotbild $imageId darf keine doppelte Lizenzangabe erzeugen",
                attributionText,
                formatted,
            )
            assertFalse(
                "Pilotbild $imageId darf keinen angehängten ' · CC'-Doppelzusatz enthalten: $formatted",
                formatted.contains(" · CC", ignoreCase = true),
            )
        }

        // 2. Sämtliche verifizierten Bilder in main/assets, archiveTest/assets und Paket #10 prüfen
        val bandsFilesToAudit = listOf(
            "main/assets/bands.json" to resolveAppFile("src/main/assets/bands.json"),
            "archiveTest/assets/bands.json" to resolveAppFile("src/archiveTest/assets/bands.json"),
            "v10/bands.json" to resolveAppFile("src/archiveTest/resources/online_test_feed/v10_band_images_verified_timestamps/bands.json"),
        )
        for ((label, bandsFile) in bandsFilesToAudit) {
            val arr = JSONArray(bandsFile.readText(Charsets.UTF_8))
            var verifiedChecked = 0
            for (i in 0 until arr.length()) {
                val imgs = arr.getJSONObject(i).optJSONArray("images") ?: continue
                for (j in 0 until imgs.length()) {
                    val img = imgs.getJSONObject(j)
                    val mver = img.optJSONObject("mediaVerification") ?: continue
                    if (mver.optString("status") != "VERIFIED") continue
                    val lic = img.getJSONObject("license")
                    val attributionText = lic.getString("attributionText")
                    val formatted = FullscreenZoomMath.formatAttributionLine(
                        author = img.optString("author"),
                        licenseName = lic.optString("licenseName"),
                        attributionText = attributionText,
                        spdxId = lic.optString("spdxId").takeIf { it.isNotBlank() },
                    )
                    assertEquals(
                        "$label (${img.getString("imageId")}): Original-Namensnennung muss exakt ohne Lizenzdopplung erhalten bleiben",
                        attributionText,
                        formatted,
                    )
                    verifiedChecked++
                }
            }
            assertTrue("$label muss mindestens 8 verifizierte Bilder geprüft haben", verifiedChecked >= 8)
        }
    }

    private fun loadSampleJpegBytes(): ByteArray {
        val img = resolveAppFile("src/main/assets/band_images/img_heavysaurus_live_2026.jpg")
        assertTrue("Pilotbild ${img.absolutePath} muss existieren", img.isFile)
        return img.readBytes()
    }

    private fun loadDirectoryBytes(dir: File): Map<String, ByteArray> {
        val out = LinkedHashMap<String, ByteArray>()
        dir.walkTopDown().filter { it.isFile }.forEach { f ->
            val rel = dir.toPath().relativize(f.toPath()).toString().replace("\\", "/")
            if (rel != "package_index.json" && rel != "package_index.json.sig") {
                out[rel] = f.readBytes()
            }
        }
        return out
    }

    private fun resolveAppFile(relativeFromAppDir: String): File {
        val direct = File(relativeFromAppDir)
        if (direct.exists()) return direct
        val fromRoot = File("app", relativeFromAppDir)
        if (fromRoot.exists()) return fromRoot
        throw AssertionError("Datei nicht gefunden: $relativeFromAppDir")
    }
}

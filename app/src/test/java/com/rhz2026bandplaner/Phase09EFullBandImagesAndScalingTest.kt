package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.BandImage
import com.rhz2026bandplaner.data.BandImageOfflineStore
import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.ImageCacheManager
import com.rhz2026bandplaner.data.ImageType
import com.rhz2026bandplaner.data.KeyStatus
import com.rhz2026bandplaner.data.LicenseInfo
import com.rhz2026bandplaner.data.LocalActivationResult
import com.rhz2026bandplaner.data.LocalPackageStore
import com.rhz2026bandplaner.data.ImageCacheKeyGenerator
import com.rhz2026bandplaner.data.VerifiedImageBytesResult
import com.rhz2026bandplaner.data.MediaVerification
import com.rhz2026bandplaner.data.OnlinePackageVerifier
import com.rhz2026bandplaner.data.OnlineUpdateManager
import com.rhz2026bandplaner.data.PackageSecurityFloor
import com.rhz2026bandplaner.data.PackageValidationResult
import com.rhz2026bandplaner.data.SafeOnlineHttpClient
import com.rhz2026bandplaner.data.SignedPackageIndexParser
import com.rhz2026bandplaner.data.TrustedSigningKey
import com.rhz2026bandplaner.data.VerifiedOnlinePackageResult
import com.rhz2026bandplaner.generator.FestivalDataPackageGenerator
import com.rhz2026bandplaner.ui.FullscreenZoomMath
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Automatisierte Regressionstests für Phase 09E:
 * - Vollständiges Bildregister über alle 167 Bandprofile & strenge Freigabefilterung
 * - Skalierbare Paketgrenzen (>100 Dateien: 120 Fotos + 8 Kerndateien = 128 Dateien)
 * - Grenzwerte (max. 50 Kerndateien, max. 500 Mediendateien, max. 100 MB Paket, 80 MB Offline-Speicher, 512 KB Index)
 * - Inhaltsadressierte Deduplizierung (`media_blobs/<sha256>.blob`) & Garbage Collection veralteter Blobs
 * - SHA-256-Wiederverwendung ohne erneuten Bild-Download (`tryReuseVerifiedLocalMediaFromSources`)
 * - Offline-Modus, Offline-Neustart, Bildwechsel, Bildwiderruf, Attribut-Dopplungsprävention
 * - Signiertes Archiv-Testpaket #11 & unveränderte historische Pakete #1–#10 sowie saubere Archiv-/Produktivtrennung
 */
class Phase09EFullBandImagesAndScalingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val trustedArchiveTestKeys = listOf(
        TrustedSigningKey("rhz-archivetest-ed25519-v12", resolveAppFile("src/archiveTest/resources/archive_test_v12.pub").readText().trim(), "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v13", resolveAppFile("src/archiveTest/resources/archive_test_v13.pub").readText().trim(), "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v14", resolveAppFile("src/archiveTest/resources/archive_test_v14.pub").readText().trim(), "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v1", "iZN5/Xv+oaY8krX9GxbiIRHhHbl8w9UNSBSjU9WEV0M=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v2", "z75ewwarT8/SieRyiycRSs1OL4TEtjZ/Paxe4XjEIz0=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v3", "FnFp9/KuyxW70aozKM45vNIsnxm9WzWhQcPcq6Qe3QE=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v4", "2jdpa1Ndc6K2f5oRhfouy42tCvIDj2tutbcq8YzMEiY=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v5", "1vOgsmr/C2TpLnfT9BZrdpk/FYzM3lBU1nezUZvewqQ=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v6", "QhYgq0++09TXkrtLC8PSrPL08Hc1TRpPtqLlT/As+eM=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v7", "xGH+DCcmWsSyLKCrB2wpG+u+3kovREgGuKBQL7V2VGM=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v8", "cY7fML672mgwdDLHobzSmm0WycJLGWyNelzr+1GUkH0=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v9", "ulGMeEGD6PcrfILp+oCwirS0grHmUzewXmOfNtTJ6S8=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v10", "m+y2FTabmjxn62Lz0MlHPmEKe4nk7X3K6gAPZaYtrnU=", "archive_test", KeyStatus.ACTIVE),
    )

    @Test
    fun test01_bandImageRegistryCompleteness167AndGeneratorStrictVerifiedFiltering() {
        val researchDir = resolveRepoFile("docs/band_research")
        val regFile = File(researchDir, "band_image_registry.json")
        assertTrue("band_image_registry.json muss existieren", regFile.isFile)

        val root = JSONObject(regFile.readText(Charsets.UTF_8))
        val bandsArr = root.getJSONArray("bands")
        assertEquals("Exakt 167 reguläre Bandprofile im Register erwartet", 167, bandsArr.length())

        val curatedIds = FestivalDataPackageGenerator.loadCuratedBandProfiles().keys
        assertEquals(167, curatedIds.size)

        val regIds = linkedSetOf<String>()
        var verifiedCount = 0
        var unverifiedCount = 0
        for (i in 0 until bandsArr.length()) {
            val b = bandsArr.getJSONObject(i)
            val bid = b.getString("bandId")
            assertTrue("Keine doppelten bandIds erlaubt: $bid", regIds.add(bid))
            when (b.getString("status")) {
                "VERIFIED" -> {
                    verifiedCount++
                    val approved = b.getJSONArray("approvedImages")
                    assertTrue(approved.length() >= 1)
                }
                "UNVERIFIED_CANDIDATE" -> {
                    unverifiedCount++
                    assertEquals(0, b.getJSONArray("approvedImages").length())
                }
            }
        }
        assertEquals(curatedIds, regIds)
        assertEquals(root.getJSONObject("summary").getJSONObject("byStatus").getInt("VERIFIED"), verifiedCount)
        assertEquals(root.getJSONObject("summary").getJSONObject("byStatus").getInt("UNVERIFIED_CANDIDATE"), unverifiedCount)
        assertEquals(11, FestivalDataPackageGenerator.loadPilotBandImages(setOf("bundled_main_and_archive", "bundled_archive_only")).size)

        // Generator darf AUSSCHLIESSLICH status==VERIFIED laden (8 in main, 11 in archiveTest), niemals UNVERIFIED_CANDIDATE!
        val mainVerified = FestivalDataPackageGenerator.loadVerifiedBandImagesFromRegistry(
            setOf("bundled_main_and_archive")
        )
        assertEquals(8, FestivalDataPackageGenerator.loadPilotBandImages(setOf("bundled_main_and_archive")).size)
        assertEquals(verifiedCount - 3, mainVerified.size)
        assertNull(mainVerified["band_rauhbein"])
        assertNotNull(mainVerified["band_alestorm"])
        assertNull(mainVerified["band_jayler"])

        val archiveVerified = FestivalDataPackageGenerator.loadVerifiedBandImagesFromRegistry(
            setOf("bundled_main_and_archive", "bundled_archive_only")
        )
        assertEquals(verifiedCount, archiveVerified.size)
    }

    @Test
    fun test02_scalingArchitectureSupportsMoreThan100FilesAndEnforcesSplitLimits() {
        assertEquals(50, FestivalDataPackageValidator.MAX_CORE_PACKAGE_FILE_COUNT)
        assertEquals(500, FestivalDataPackageValidator.MAX_MEDIA_FILES_PER_PACKAGE)
        assertEquals(550, FestivalDataPackageValidator.MAX_PACKAGE_FILE_COUNT)
        assertEquals(100L * 1024L * 1024L, FestivalDataPackageValidator.MAX_TOTAL_PACKAGE_SIZE_BYTES)
        assertEquals(80L * 1024L * 1024L, ImageCacheManager.MAX_OFFLINE_STORAGE_BYTES)
        assertEquals(512L * 1024L, SafeOnlineHttpClient.MAX_INDEX_BYTES)

        // Paket mit 120 verifizierten Bandfotos + 8 Kerndateien = 128 Dateien (> altes 100-Dateien-Limit!)
        val v10Map = loadDirectoryBytes(resolveAppFile("src/archiveTest/resources/online_test_feed/v10_band_images_verified_timestamps"))
        val pkg128 = v10Map.filterKeys {
            it != "package_index.json" && it != "package_index.json.sig" && !it.startsWith("band_images/")
        }.toMutableMap()

        val bandsArr = JSONArray(String(pkg128["bands.json"]!!, Charsets.UTF_8))
        var added = 0
        for (i in 0 until bandsArr.length()) {
            val bObj = bandsArr.getJSONObject(i)
            bObj.put("images", JSONArray())
            if (added < 120) {
                val bandId = bObj.getString("bandId")
                val imgId = "img_scale_${added.toString().padStart(3, '0')}"
                val relPath = "band_images/$imgId.jpg"
                val jpegBytes = minimalJpegBytes(added)
                pkg128[relPath] = jpegBytes
                val sha = FestivalDataPackageValidator.computeSha256(jpegBytes)
                val imgObj = buildSignedBandImageJson(bandId, imgId, relPath, sha, jpegBytes.size)
                bObj.put("images", JSONArray().put(imgObj))
                added++
            }
        }
        pkg128["bands.json"] = bandsArr.toString(2).toByteArray(Charsets.UTF_8)
        assertEquals(128, pkg128.size)

        val valRes = FestivalDataPackageValidator.validatePackageFiles(
            fileMap = pkg128,
            expectedManifestSha256 = FestivalDataPackageValidator.computeSha256(pkg128["manifest.json"]!!),
            expectedPackageChecksums = pkg128.mapValues { FestivalDataPackageValidator.computeSha256(it.value) },
        )
        assertTrue("Paket mit 128 Dateien (120 Fotos) muss valide sein: $valRes", valRes is PackageValidationResult.Success)
        val okPkg = valRes as PackageValidationResult.Success
        assertEquals(120, okPkg.approvedImagesMap.size)

        // Auch SignedPackageIndexParser akzeptiert 128 Dateibindungen!
        val indexFilesArr = JSONArray()
        pkg128.toSortedMap().forEach { (rel, bytes) ->
            indexFilesArr.put(JSONObject().apply {
                put("path", rel)
                put("sizeBytes", bytes.size)
                put("sha256", FestivalDataPackageValidator.computeSha256(bytes))
            })
        }
        val syntheticIndexJson = JSONObject().apply {
            put("schemaVersion", 1)
            put("channel", "archive_test")
            put("packageSequence", 12)
            put("publishedAt", "2027-05-15T12:00:00Z")
            put("keyId", "rhz-archivetest-ed25519-v10")
            put("latestYear", 2027)
            put("years", JSONArray().apply {
                put(JSONObject().apply { put("festivalId", "rhz-2025"); put("year", 2025); put("dataVersion", 1) })
                put(JSONObject().apply { put("festivalId", "rhz-2026"); put("year", 2026); put("dataVersion", 1) })
                put(JSONObject().apply { put("festivalId", "rhz-2027"); put("year", 2027); put("dataVersion", 12) })
            })
            put("files", indexFilesArr)
        }.toString(2)
        val parsedIdx = requireNotNull(SignedPackageIndexParser.parseStrict(syntheticIndexJson).first)
        assertEquals(128, parsedIdx.files.size)

        // Negativtest A: >50 Kerndateien werden strikt abgelehnt!
        val tooManyCore = pkg128.filterKeys { !it.startsWith("band_images/") }.toMutableMap()
        repeat(45) { idx ->
            tooManyCore["extra_core_$idx.json"] = "{}".toByteArray(Charsets.UTF_8)
        }
        val coreRes = FestivalDataPackageValidator.validatePackageFiles(
            fileMap = tooManyCore,
            expectedManifestSha256 = FestivalDataPackageValidator.computeSha256(tooManyCore["manifest.json"]!!),
            expectedPackageChecksums = tooManyCore.mapValues { FestivalDataPackageValidator.computeSha256(it.value) },
        )
        assertTrue("Über 50 Kerndateien müssen abgelehnt werden", coreRes is PackageValidationResult.Error)

        // Negativtest B: >500 Mediendateien im Index werden strikt abgelehnt!
        val over500Arr = JSONArray()
        over500Arr.put(JSONObject().apply { put("path", "manifest.json"); put("sizeBytes", 10); put("sha256", "a".repeat(64)) })
        repeat(501) { idx ->
            over500Arr.put(JSONObject().apply {
                put("path", "band_images/img_over_$idx.jpg")
                put("sizeBytes", 100)
                put("sha256", "b".repeat(64))
            })
        }
        val over500Json = JSONObject(syntheticIndexJson).apply { put("files", over500Arr) }.toString()
        val (invalidIndex, errors) = SignedPackageIndexParser.parseStrict(over500Json)
        assertNull(invalidIndex)
        assertTrue(errors.isNotEmpty())
    }

    @Test
    fun test03_contentAddressedMediaBlobsDeduplicationZeroRedownloadAndGarbageCollection() {
        val storeRoot = tempFolder.newFolder("local_store_dedup")
        val store = LocalPackageStore(storeRoot, trustedArchiveTestKeys, "archive_test")

        val v10Map = loadDirectoryBytes(resolveAppFile("src/archiveTest/resources/online_test_feed/v10_band_images_verified_timestamps"))
        val v11Map = loadDirectoryBytes(resolveAppFile("src/archiveTest/resources/online_test_feed/v11_media_scaling_dedup"))

        val v10Verified = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = v10Map["package_index.json"]!!,
            signatureText = v10Map.getValue("package_index.json.sig").decodeToString().trim(),
            fileBytesMap = v10Map.filterKeys { it != "package_index.json" && it != "package_index.json.sig" },
            trustedKeys = trustedArchiveTestKeys,
            expectedChannel = "archive_test",
            securityFloor = PackageSecurityFloor(highestAcceptedSequence = 0),
        )
        assertTrue("Paket #10 muss gültig sein: $v10Verified", v10Verified is VerifiedOnlinePackageResult.Valid)
        val act10 = store.stageAndActivate((v10Verified as VerifiedOnlinePackageResult.Valid))
        assertTrue("Aktivierung #10 muss gelingen: $act10", act10 is LocalActivationResult.Activated)
        assertEquals(12, store.mediaBlobCount())
        val blobBytesAfter10 = store.totalMediaBlobBytes()
        assertTrue(blobBytesAfter10 > 1_000_000L)

        // Paket #11 hat dieselben 12 verifizierten Fotos -> SHA-256-Wiederverwendung MUSS 12/12 lokal liefern (0 Bytes Netzdownload!)
        val v11Index = requireNotNull(SignedPackageIndexParser.parseStrict(v11Map.getValue("package_index.json").decodeToString()).first)
        val mediaBindings = v11Index.files.filter { it.path.startsWith("band_images/") }
        assertEquals(12, mediaBindings.size)
        val offlineStore = BandImageOfflineStore(tempFolder.newFolder("offline_store"))
        var reusedCount = 0
        for (binding in mediaBindings) {
            val reused = OnlineUpdateManager.tryReuseVerifiedLocalMediaFromSources(
                binding = binding,
                store = store,
                offlineStore = offlineStore,
                bundledAssetReader = { null },
            )
            assertNotNull("Unverändertes Foto ${binding.path} muss lokal per SHA-256 wiederverwendet werden", reused)
            assertArrayEquals(v11Map[binding.path]!!, reused)
            reusedCount++
        }
        assertEquals(12, reusedCount)

        // Manipulierter Hash darf NIEMALS aus dem lokalen Speicher wiederverwendet werden
        val wrongHashReuse = OnlineUpdateManager.tryReuseVerifiedLocalMediaFromSources(
            binding = mediaBindings.first().copy(sha256 = "f".repeat(64)),
            store = store,
            offlineStore = offlineStore,
            bundledAssetReader = { null },
        )
        assertNull(wrongHashReuse)

        // Aktivierung #11 nach #10: media_blobs bleibt EXAKT bei 12 Blobs (1x statt 2x Speicherbedarf!)
        val v11Verified = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = v11Map["package_index.json"]!!,
            signatureText = v11Map.getValue("package_index.json.sig").decodeToString().trim(),
            fileBytesMap = v11Map.filterKeys { it != "package_index.json" && it != "package_index.json.sig" },
            trustedKeys = trustedArchiveTestKeys,
            expectedChannel = "archive_test",
            securityFloor = store.readSecurityFloor(),
        )
        assertTrue("Paket #11 muss nach #10 gültig sein: $v11Verified", v11Verified is VerifiedOnlinePackageResult.Valid)
        val act11 = store.stageAndActivate((v11Verified as VerifiedOnlinePackageResult.Valid))
        assertTrue("Aktivierung #11 muss gelingen: $act11", act11 is LocalActivationResult.Activated)
        assertEquals("Deduplizierung: weiterhin genau 12 Blobs statt 24", 12, store.mediaBlobCount())
        assertEquals("Deduplizierung: identische Gesamtgröße der Blobs", blobBytesAfter10, store.totalMediaBlobBytes())

        // Offline-Neustart-Simulation: Neue LocalPackageStore-Instanz lädt #11 + alle 12 deduplizierten Fotos direkt von Disk!
        val restartedStore = LocalPackageStore(storeRoot, trustedArchiveTestKeys, "archive_test")
        val loadedAfterRestart = restartedStore.loadActiveOrFallbackPackage()
        assertNotNull("Offline-Neustart muss aktives Paket #11 laden", loadedAfterRestart)
        assertEquals(11, loadedAfterRestart!!.index.packageSequence)
        for (binding in mediaBindings) {
            val resolved = restartedStore.resolveActivePackageMediaFile(binding.path)
            assertNotNull("Dedup-Foto ${binding.path} muss nach Neustart auflösbar sein", resolved)
            assertTrue(resolved!!.isFile)
            assertEquals(binding.sha256, FestivalDataPackageValidator.computeSha256(resolved.readBytes()))
        }
    }

    @Test
    fun test04_offlineSwapRevocationCleanupAndAttributionDeduplication() {
        val offlineRoot = tempFolder.newFolder("offline_lifecycle")
        val cache = BandImageOfflineStore(offlineRoot)

        val jpegV1 = minimalJpegBytes(101)
        val shaV1 = FestivalDataPackageValidator.computeSha256(jpegV1)
        val jpegV2 = minimalJpegBytes(202)
        val shaV2 = FestivalDataPackageValidator.computeSha256(jpegV2)

        val imgV1 = buildVerifiedBandImage("band_accept", "img_accept_v1", shaV1, jpegV1.size)
        val imgV2 = buildVerifiedBandImage("band_accept", "img_accept_v2", shaV2, jpegV2.size)

        // 1. Offline speichern & ohne Netzwerk lesen
        assertTrue(cache.storeVerifiedImageBytesAtomic("band_accept", imgV1, jpegV1))
        val afterRestartCache = BandImageOfflineStore(offlineRoot)
        fun bytes(image: BandImage) = afterRestartCache.readVerifiedImageBytes("band_accept", image)
        fun key(image: BandImage) = ImageCacheKeyGenerator.generateCacheKey(
            "band_accept", image.imageId, image.url, image.checksum
        )
        assertArrayEquals(jpegV1, (bytes(imgV1) as VerifiedImageBytesResult.Valid).bytes)

        // 2. Bildwechsel v1 -> v2 + Bereinigung alter Bilddatei
        assertTrue(afterRestartCache.storeVerifiedImageBytesAtomic("band_accept", imgV2, jpegV2))
        afterRestartCache.evictSupersededImagesForBand("band_accept", setOf(key(imgV2)))
        assertEquals(VerifiedImageBytesResult.Missing, bytes(imgV1))
        assertArrayEquals(jpegV2, (bytes(imgV2) as VerifiedImageBytesResult.Valid).bytes)

        // 3. Manipulierte Datei auf Disk wird sofort erkannt und verworfen
        val storedFile = afterRestartCache.resolveSafeFile(key(imgV2))
        assertNotNull(storedFile)
        storedFile!!.writeBytes(bTamperedBytes())
        assertTrue(bytes(imgV2) is VerifiedImageBytesResult.Corrupted)

        // 4. Widerruf (REVOKED) blockiert sofort und entfernt persistierte Kopie
        assertTrue(afterRestartCache.storeVerifiedImageBytesAtomic("band_accept", imgV2, jpegV2))
        val revokedV2 = imgV2.copy(
            mediaVerification = imgV2.mediaVerification!!.copy(
                status = MediaVerification.STATUS_REVOKED,
                revokedAt = "2027-05-20T10:00:00Z",
                revocationReason = "Rechtewiderruf",
            ),
            isApproved = false,
        )
        afterRestartCache.evictImage("band_accept", revokedV2)
        assertEquals(VerifiedImageBytesResult.Missing, bytes(imgV2))
        assertFalse(revokedV2.mediaVerification!!.isValidVerifiedFor("band_accept", revokedV2))

        // 5. Verhinderung von Urheber- und Lizenzdopplungen
        val dedupLine = FullscreenZoomMath.formatAttributionLine(
            author = "Sven Mandel",
            licenseName = "CC BY-SA 4.0",
            spdxId = "CC-BY-SA-4.0",
            attributionText = "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
        )
        assertEquals(1, Regex("Sven Mandel", RegexOption.IGNORE_CASE).findAll(dedupLine).count())
        assertEquals(1, Regex("CC[\\s-]BY-SA[\\s-]4\\.0", RegexOption.IGNORE_CASE).findAll(dedupLine).count())
    }

    @Test
    fun test05_allHistoricalPackagesV1ThroughV11VerifyAndProductionIsIsolatedFromArchiveTest() {
        val feedRoot = resolveAppFile("src/archiveTest/resources/online_test_feed")
        val scenarios = listOf(
            "v1_no_update" to 1,
            "v2_update_available" to 2,
            "v3_key_rotation" to 3,
            "v4_alarm_update" to 4,
            "v5_band_profiles" to 5,
            "v6_band_profiles_editorial" to 6,
            "v7_band_profiles_rauhbein" to 7,
            "v8_new_band_spotify" to 8,
            "v9_band_images" to 9,
            "v10_band_images_verified_timestamps" to 10,
            "v11_media_scaling_dedup" to 11,
            "v12_reviewed_media" to 12,
            "v13_reviewed_media" to 13,
            "v14_reviewed_media" to 14,
        )
        var floor = PackageSecurityFloor(highestAcceptedSequence = 0)
        for ((folder, expectedSeq) in scenarios) {
            val map = loadDirectoryBytes(File(feedRoot, folder))
            val res = OnlinePackageVerifier.verifyCompletePackage(
                indexBytes = map["package_index.json"]!!,
                signatureText = map.getValue("package_index.json.sig").decodeToString().trim(),
                fileBytesMap = map.filterKeys { it != "package_index.json" && it != "package_index.json.sig" },
                trustedKeys = trustedArchiveTestKeys,
                expectedChannel = "archive_test",
                securityFloor = floor,
            )
            assertTrue("Signiertes Paket $folder (#$expectedSeq) muss gültig sein: $res", res is VerifiedOnlinePackageResult.Valid)
            val valid = (res as VerifiedOnlinePackageResult.Valid)
            assertEquals(expectedSeq, valid.index.packageSequence)
            floor = PackageSecurityFloor(
                highestAcceptedSequence = valid.index.packageSequence,
                highestAcceptedYearVersions = valid.index.years.associate { it.year to it.dataVersion },
            )
        }

        // Strikte Trennung Produktiv- vs. Archiv-Testdaten
        val mainAssets = resolveAppFile("src/main/assets")
        assertFalse("main/assets darf kein festival_2025.json enthalten", File(mainAssets, "json/festival_2025.json").exists())
        val mainImgNames = File(mainAssets, "band_images").listFiles()?.map { it.name }?.sorted() ?: emptyList()
        val expected = FestivalDataPackageGenerator.loadVerifiedBandImagesFromRegistry(setOf("bundled_main_and_archive"))
        assertEquals(expected.values.flatten().map { File(it.getString("localAssetPath")).name }.sorted(), mainImgNames)
        assertFalse(mainImgNames.any { it.contains("apocalyptica") || it.contains("aephanemer") || it.contains("powerwolf") || it.contains("sabaton") })
    }

    @Test
    fun signedReviewUpdatesReuseAllPreviousPhotosAndSurviveRestart() {
        val root = tempFolder.newFolder("review-updates")
        val store = LocalPackageStore(root, trustedArchiveTestKeys, "archive_test")
        var previousPhotos = emptySet<String>()
        for ((folder, expectedNew) in listOf(
            "v11_media_scaling_dedup" to 12, "v12_reviewed_media" to 32, "v13_reviewed_media" to 2,
            "v14_reviewed_media" to 0
        )) {
            val files = loadDirectoryBytes(resolveAppFile("src/archiveTest/resources/online_test_feed/$folder"))
            val verified = OnlinePackageVerifier.verifyCompletePackage(
                files.getValue("package_index.json"), files.getValue("package_index.json.sig").decodeToString().trim(),
                files.filterKeys { it != "package_index.json" && it != "package_index.json.sig" },
                trustedArchiveTestKeys, "archive_test", securityFloor = store.readSecurityFloor()
            )
            assertTrue("$folder: $verified", verified is VerifiedOnlinePackageResult.Valid)
            val valid = verified as VerifiedOnlinePackageResult.Valid
            val media = valid.index.files.filter { it.path.startsWith("band_images/") }
            var downloads = 0
            media.forEach { binding ->
                val reused = OnlineUpdateManager.tryReuseVerifiedLocalMediaFromSources(binding, store)
                if (binding.sha256 in previousPhotos) assertArrayEquals(files.getValue(binding.path), reused)
                else {
                    assertNull(reused)
                    downloads++
                }
            }
            assertEquals(expectedNew, downloads)
            assertTrue(store.stageAndActivate(valid) is LocalActivationResult.Activated)
            val restarted = LocalPackageStore(root, trustedArchiveTestKeys, "archive_test")
            assertEquals(valid.index.packageSequence, restarted.loadActiveOrFallbackPackage()?.index?.packageSequence)
            media.forEach { assertArrayEquals(files.getValue(it.path), restarted.resolveActivePackageMediaFile(it.path)?.readBytes()) }
            previousPhotos = media.map { it.sha256 }.toSet()
            assertEquals(previousPhotos.size, store.mediaBlobCount())
        }
    }

    private fun minimalJpegBytes(seed: Int): ByteArray {
        val marker = "RHZ_SCALE_${seed.toString().padStart(4, '0')}".toByteArray(Charsets.US_ASCII)
        val header = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(),
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01, 0x01, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00,
            0xFF.toByte(), 0xFE.toByte(), 0x00, 0x10,
        )
        val footer = byteArrayOf(0xFF.toByte(), 0xD9.toByte())
        return header + marker + footer
    }

    private fun bTamperedBytes(): ByteArray = "TAMPERED_NOT_A_JPEG".toByteArray(Charsets.UTF_8)

    private fun buildVerifiedBandImage(bandId: String, imageId: String, sha256: String, sizeBytes: Int): BandImage {
        val base = BandImage(
            imageId = imageId,
            imageType = ImageType.PHOTO,
            url = "https://thumb.wikimedia.org/wikipedia/commons/thumb/a/a1/$imageId.jpg/960px-$imageId.jpg",
            title = "File:$imageId.jpg",
            caption = "Test live",
            author = "Test Author",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:$imageId.jpg",
            localAssetPath = "band_images/$imageId.jpg",
            checksum = sha256,
            mimeType = "image/jpeg",
            width = 960,
            height = 640,
            fileSizeBytes = sizeBytes.toLong(),
            focalBiasY = 0.3f,
            license = LicenseInfo(
                licenseName = "CC BY-SA 4.0",
                spdxId = "CC-BY-SA-4.0",
                url = "https://creativecommons.org/licenses/by-sa/4.0/",
                attributionText = "Test Author, CC BY-SA 4.0, via Wikimedia Commons",
            ),
            mediaVerification = null,
            isApproved = false,
        )
        val approvalHash = MediaVerification.computeApprovalSha256(bandId, base)
        return base.copy(
            mediaVerification = MediaVerification(
                status = MediaVerification.STATUS_VERIFIED,
                verifiedBandId = bandId,
                verifiedImageId = imageId,
                verifiedSha256 = sha256,
                verifiedAt = "2026-12-12T12:11:20Z",
                approvalSha256 = approvalHash,
                sourceUrl = base.sourceUrl,
            ),
            isApproved = true,
        )
    }

    private fun buildSignedBandImageJson(
        bandId: String,
        imageId: String,
        relPath: String,
        sha256: String,
        sizeBytes: Int,
    ): JSONObject {
        val img = buildVerifiedBandImage(bandId, imageId, sha256, sizeBytes).copy(localAssetPath = relPath)
        val approvalHash = MediaVerification.computeApprovalSha256(bandId, img)
        return JSONObject().apply {
            put("imageId", img.imageId)
            put("imageType", "PHOTO")
            put("url", img.url)
            put("title", img.title)
            put("caption", img.caption)
            put("author", img.author)
            put("sourceUrl", img.sourceUrl)
            put("localAssetPath", relPath)
            put("checksum", sha256)
            put("mimeType", "image/jpeg")
            put("width", 960)
            put("height", 640)
            put("fileSizeBytes", sizeBytes)
            put("focalBiasY", 0.3)
            put("license", JSONObject().apply {
                put("licenseName", "CC BY-SA 4.0")
                put("spdxId", "CC-BY-SA-4.0")
                put("url", "https://creativecommons.org/licenses/by-sa/4.0/")
                put("attributionText", "Test Author, CC BY-SA 4.0, via Wikimedia Commons")
            })
            put("mediaVerification", JSONObject().apply {
                put("status", "VERIFIED")
                put("verifiedBandId", bandId)
                put("verifiedImageId", imageId)
                put("verifiedSha256", sha256)
                put("verifiedAt", "2026-12-12T12:11:20Z")
                put("approvalSha256", approvalHash)
                put("sourceUrl", img.sourceUrl)
            })
        }
    }

    private fun resolveAppFile(relPath: String): File {
        val candidates = listOf(File(relPath), File("app", relPath))
        return candidates.firstOrNull { it.exists() }
            ?: throw IllegalStateException("Pfad nicht gefunden: $relPath")
    }

    private fun resolveRepoFile(relPath: String): File {
        val candidates = listOf(File(relPath), File("..", relPath))
        return candidates.firstOrNull { it.exists() }
            ?: throw IllegalStateException("Repo-Pfad nicht gefunden: $relPath")
    }

    private fun loadDirectoryBytes(dir: File): Map<String, ByteArray> {
        val map = linkedMapOf<String, ByteArray>()
        dir.walkTopDown().filter { it.isFile }.forEach { f ->
            val rel = f.relativeTo(dir).path.replace('\\', '/')
            map[rel] = f.readBytes()
        }
        return map
    }
}

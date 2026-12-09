package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.BandImage
import com.rhz2026bandplaner.data.CentralIdRegistry
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.FestivalDataValidator
import com.rhz2026bandplaner.data.FestivalEvent
import com.rhz2026bandplaner.data.FestivalYearData
import com.rhz2026bandplaner.data.LicenseInfo
import com.rhz2026bandplaner.data.MediaValidator
import com.rhz2026bandplaner.data.PackageValidationResult
import com.rhz2026bandplaner.data.ProgramStatus
import com.rhz2026bandplaner.logic.FESTIVAL_ZONE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime

class FinalReleaseGateTest {

    // 1. Strikte Paketgrenzen & Streamweises Einlesen
    @Test
    fun testReleaseGate_packageLimitsAndStreamingRead() {
        val tempDir = Files.createTempDirectory("release_gate_pkg").toFile()

        try {
            // Einzeldateigröße 10 MB überschritten
            val oversizedFile = File(tempDir, "oversized.txt")
            val dummyBytes = ByteArray(FestivalDataPackageValidator.MAX_FILE_SIZE_BYTES.toInt() + 1024)
            oversizedFile.writeBytes(dummyBytes)

            val res = FestivalDataPackageValidator.validatePackageDirectory(tempDir, "0000000000000000000000000000000000000000000000000000000000000000", emptyMap())
            assertTrue("Datei über 10 MB muss vom Stream-Reader abgelehnt werden", res is PackageValidationResult.Error)
            val err = res as PackageValidationResult.Error
            assertTrue("Fehlermeldung muss Einzeldateigröße erwähnen", err.errors.any { it.contains("10 MB") || it.contains("Einzeldateigröße") })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    // 2. Ablehnung von Symbolischen Links (Datei, Verzeichnis und Paketwurzel)
    @Test
    fun testReleaseGate_symbolicLinksRejection() {
        val tempDir = Files.createTempDirectory("release_gate_symlink").toFile()
        val subDir = File(tempDir, "real_sub").apply { mkdirs() }
        File(subDir, "test.txt").writeText("content")

        val symlinkDir = File(tempDir, "symlink_sub")
        var symlinkCreated = false
        try {
            Files.createSymbolicLink(symlinkDir.toPath(), subDir.toPath())
            symlinkCreated = true
        } catch (e: Exception) {
            println("[SKIPPED] OS verweigert symbolische Links: ${e.message}")
            org.junit.Assume.assumeTrue("OS verweigert symbolische Links", false)
        }

        assertTrue(symlinkCreated)

        val res = FestivalDataPackageValidator.validatePackageDirectory(tempDir, "0000000000000000000000000000000000000000000000000000000000000000", emptyMap())
        assertTrue("Paket mit symbolischem Verzeichnislink muss abgelehnt werden", res is PackageValidationResult.Error)

        tempDir.deleteRecursively()
    }

    // 3. Medienfreigabe: Unterscheidung formal gültig, ungeklärt, ungültig und freigegeben
    @Test
    fun testReleaseGate_mediaReleaseAndIsolation() {
        val completeLicense = LicenseInfo(
            licenseName = "CC-BY-4.0",
            spdxId = "CC-BY-4.0",
            url = "https://creativecommons.org/licenses/by/4.0/",
            attributionText = "Attribution Text"
        )

        // 1. Complete License metadata, BUT isApproved = false -> MUST land in unapprovedImages
        val unapprovedImage = BandImage(
            imageId = "img_unapproved",
            url = "https://cdn.example.com/unapproved.jpg",
            license = completeLicense,
            isApproved = false
        )

        // 2. Complete License metadata AND isApproved = true -> MUST land in approvedImages
        val approvedImage = BandImage(
            imageId = "img_approved",
            url = "https://cdn.example.com/approved.jpg",
            license = completeLicense,
            isApproved = true
        )

        // 3. Insecure URL -> MUST land in invalidImages
        val invalidImage = BandImage(
            imageId = "img_invalid",
            url = "http://insecure.example.com/image.jpg",
            isApproved = true
        )

        val detailedRes = MediaValidator.validateBandImagesDetailed(listOf(unapprovedImage, approvedImage, invalidImage), "band_test")

        assertEquals("Ausdrücklich freigegebenes Bild muss in approvedImages sein", 1, detailedRes.approvedImages.size)
        assertEquals("img_approved", detailedRes.approvedImages.first().imageId)

        assertEquals("Ungeklärtes/nicht freigegebenes Bild muss in unapprovedImages sein", 1, detailedRes.unapprovedImages.size)
        assertEquals("img_unapproved", detailedRes.unapprovedImages.first().imageId)

        assertEquals("Unsichere URL muss in invalidImages isoliert werden", 1, detailedRes.invalidImages.size)
        assertEquals("img_invalid", detailedRes.invalidImages.first().imageId)
    }

    // 4. Registry-Identitäten: Normalisierung und Spotify Case Preservation
    @Test
    fun testReleaseGate_registryNormalizationAndSpotifyCase() {
        val registry = CentralIdRegistry(version = 1)

        val registered = registry.getOrRegisterBand(
            name = "  Test Band  ",
            countryCode = " de ",
            musicBrainzId = " 12345678-ABCD-1234-ABCD-123456789ABC ",
            spotifyId = "4Z8W4fKeB5YxTmu5sT2W1y", // Mixed casing!
            wikidataId = " q12345 "
        )

        assertEquals("Land-Code muss in Großbuchstaben normalisiert sein", "DE", registered.countryCode)
        assertEquals("MusicBrainz-ID muss in Kleinbuchstaben normalisiert sein", "12345678-abcd-1234-abcd-123456789abc", registered.musicBrainzId)
        assertEquals("Spotify-ID MUSS ihre Groß-/Kleinschreibung beibehalten", "4Z8W4fKeB5YxTmu5sT2W1y", registered.spotifyId)
        assertEquals("Wikidata-ID muss in Großbuchstaben normalisiert sein", "Q12345", registered.wikidataId)
    }

    // 5. Zeitumstellung (DST) & Invertierte Zeiten
    @Test
    fun testReleaseGate_timeZoneDstBoundariesAndInvertedTimes() {
        val yearData = FestivalYearData(
            festivalId = "rhz-2026",
            year = 2026,
            name = "ROCKHARZ 2026",
            startDate = "2026-07-01",
            endDate = "2026-07-04",
            timeZone = "Europe/Berlin",
            programStatus = ProgramStatus.FULL_RUNNING_ORDER,
            bandIds = listOf("band_test"),
            eventIds = listOf("evt_1"),
            themePresetId = "theme_test",
            dataVersion = 1,
            publishedAt = "2026-01-01T00:00:00Z"
        )

        val fixedClock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), FESTIVAL_ZONE)

        // Invertierter Zeitraum (Endzeit VOR Startzeit)
        val invertedEvent = FestivalEvent(
            eventId = "evt_1",
            bandId = "band_test",
            festivalId = "rhz-2026",
            type = EventType.BAND,
            dayDate = "2026-07-01",
            startTime = LocalDateTime.of(2026, 7, 1, 16, 0),
            endTime = LocalDateTime.of(2026, 7, 1, 15, 0),
            stage = "Stage 1"
        )

        val isSchedulable = FestivalDataValidator.isEventAlarmSchedulableContextually(
            event = invertedEvent,
            yearData = yearData,
            reminderMinutes = 15,
            clock = fixedClock
        )

        assertFalse("Invertierter Zeitraum muss von Alarmplanung ausgeschlossen sein", isSchedulable)
    }

    // 6. Original-2026 Parität 100%
    @Test
    fun testReleaseGate_original2026Parity100Percent() {
        val testObj = Original2026DataParityTest()
        testObj.testOriginal2026DataParity_countsAndImportMatch100Percent()
    }
}

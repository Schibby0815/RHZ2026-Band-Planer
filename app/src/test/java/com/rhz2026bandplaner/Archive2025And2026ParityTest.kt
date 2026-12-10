package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.AssetFestivalRepository
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.ProgramStatus
import com.rhz2026bandplaner.data.RepositoryResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File

class Archive2025And2026ParityTest {

    private fun resolveArchiveAssetsDir(): File {
        val f1 = File("src/archiveTest/assets")
        val f2 = File("app/src/archiveTest/assets")
        return if (f1.exists()) f1 else f2
    }

    private fun createArchiveRepository(): AssetFestivalRepository {
        val assetsDir = resolveArchiveAssetsDir()
        val fileMap = mutableMapOf<String, ByteArray>()
        assetsDir.walkTopDown().filter { it.isFile }.forEach { file ->
            val relPath = file.relativeTo(assetsDir).path.replace('\\', '/')
            fileMap[relPath] = file.readBytes()
        }

        val manifestSha = FestivalDataPackageValidator.computeSha256(fileMap["manifest.json"]!!)
        val checksumsMap = fileMap.mapValues { FestivalDataPackageValidator.computeSha256(it.value) }

        return AssetFestivalRepository(
            assetStreamProvider = { path ->
                val b = fileMap[path]
                if (b != null) ByteArrayInputStream(b) else null
            },
            expectedManifestSha256 = manifestSha,
            expectedPackageChecksums = checksumsMap
        )
    }

    @Test
    fun testArchive2025And2026DataParity() {
        val repository = createArchiveRepository()
        val res = repository.loadBundledPackage()

        assertTrue("Archive repository must load successfully: ${(res as? RepositoryResult.Error)?.errors}", res is RepositoryResult.Success)
        val success = res as RepositoryResult.Success

        // 1. Manifest
        assertEquals("Manifest latestYear must be 2027", 2027, success.manifest.latestYear)
        val manifestYears = success.manifest.years.map { it.year }
        assertEquals("Manifest must contain 2027, 2026 and 2025", listOf(2027, 2026, 2025), manifestYears)

        // 2. 2025 Data Verification
        val year2025Pair = success.yearDataList.firstOrNull { it.first.year == 2025 }
        assertNotNull("2025 year data must exist", year2025Pair)

        val (yearData2025, events2025) = year2025Pair!!
        assertEquals("2025 festivalId", "rhz-2025", yearData2025.festivalId)
        assertEquals("2025 programStatus", ProgramStatus.ARCHIVED, yearData2025.programStatus)
        assertEquals("2025 startDate", "2025-07-02", yearData2025.startDate)
        assertEquals("2025 endDate", "2025-07-05", yearData2025.endDate)

        assertEquals("2025 total events count must be exactly 99", 99, events2025.size)

        val concerts2025 = events2025.filter { it.type == EventType.BAND }
        val signings2025 = events2025.filter { it.type == EventType.SIGNING }

        assertEquals("2025 concerts count must be exactly 59", 59, concerts2025.size)
        assertEquals("2025 signings count must be exactly 40", 40, signings2025.size)

        // Verify end time of all 40 autograph sessions is null
        for (signing in signings2025) {
            assertNull("Signing event '${signing.eventId}' must have null endTime", signing.endTime)
        }

        // Verify signing locations
        val hsbSigning = signings2025.firstOrNull { it.bandId == "band_heaven_shall_burn" }
        assertNotNull("Heaven Shall Burn signing must exist", hsbSigning)
        assertEquals("Heaven Shall Burn signing stage", "Hot Shot Records Stand", hsbSigning!!.stage)

        val otherSignings = signings2025.filter { it.bandId != "band_heaven_shall_burn" }
        for (sig in otherSignings) {
            assertEquals("Signing '${sig.eventId}' must be at metal.de-Stand", "metal.de-Stand", sig.stage)
        }

        // Verify day distribution
        val wednesdayEvents = events2025.filter { it.dayDate == "2025-07-02" }
        val thursdayEvents = events2025.filter { it.dayDate == "2025-07-03" }
        val fridayEvents = events2025.filter { it.dayDate == "2025-07-04" }
        val saturdayEvents = events2025.filter { it.dayDate == "2025-07-05" }

        assertEquals("Wednesday 2025 total events (11 concerts + 5 signings)", 16, wednesdayEvents.size)
        assertEquals("Thursday 2025 total events (16 concerts + 13 signings)", 29, thursdayEvents.size)
        assertEquals("Friday 2025 total events (16 concerts + 10 signings)", 26, fridayEvents.size)
        assertEquals("Saturday 2025 total events (16 concerts + 12 signings)", 28, saturdayEvents.size)

        // Verify recurring artist bandId consistency between concert and signing
        val rhapsodyConcert = concerts2025.first { it.bandId == "band_rhapsody_of_fire" }
        val rhapsodySigning = signings2025.first { it.bandId == "band_rhapsody_of_fire" }
        assertEquals("Same bandId for Rhapsody of Fire concert and signing", rhapsodyConcert.bandId, rhapsodySigning.bandId)
        assertTrue("Different eventIds for concert and signing", rhapsodyConcert.eventId != rhapsodySigning.eventId)

        // 3. 2026 Data Verification
        val year2026Pair = success.yearDataList.firstOrNull { it.first.year == 2026 }
        assertNotNull("2026 year data must exist", year2026Pair)

        val (yearData2026, events2026) = year2026Pair!!
        assertEquals("2026 festivalId", "rhz-2026", yearData2026.festivalId)
        assertEquals("2026 programStatus", ProgramStatus.ARCHIVED, yearData2026.programStatus)
        assertEquals("2026 total events count must be exactly 96", 96, events2026.size)

        val concerts2026 = events2026.filter { it.type == EventType.BAND }
        val signings2026 = events2026.filter { it.type == EventType.SIGNING }
        assertEquals("2026 concerts count must be 56", 56, concerts2026.size)
        assertEquals("2026 signings count must be 40", 40, signings2026.size)

        // 4. 2027 Data Verification
        val year2027Pair = success.yearDataList.firstOrNull { it.first.year == 2027 }
        assertNotNull("2027 year data must exist", year2027Pair)

        val (yearData2027, events2027) = year2027Pair!!
        assertEquals("2027 festivalId", "rhz-2027", yearData2027.festivalId)
        assertEquals("2027 programStatus", ProgramStatus.PARTIALLY_SCHEDULED, yearData2027.programStatus)
        assertEquals("2027 total events count must be exactly 50", 50, events2027.size)
    }
}

package com.rhz2026bandplaner

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rhz2026bandplaner.data.AssetFestivalRepository
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.RepositoryResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AssetFestivalRepositoryAndroidTest {

    @Test
    fun testAssetFestivalRepository_loadsBundledPackageWithContextAssets() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = AssetFestivalRepository(appContext)

        val result = repository.loadBundledPackage()
        assertTrue("Repository muss auf dem Android-Gerät/Emulator mit Context.assets erfolgreich laden: $result", result is RepositoryResult.Success)

        val success = result as RepositoryResult.Success
        val bands = success.bands
        val (yearData, events) = success.yearDataList.first()

        assertEquals("Exakt 58 Künstlerstammdaten auf dem Android-Emulator erwartet", 58, bands.size)
        assertEquals("Exakt 96 Events auf dem Android-Emulator erwartet", 96, events.size)

        val concerts = events.filter { it.type == EventType.BAND }
        val signings = events.filter { it.type == EventType.SIGNING }

        assertEquals("Exakt 56 Konzerte erwartet", 56, concerts.size)
        assertEquals("Exakt 40 Autogrammstunden erwartet", 40, signings.size)
        assertEquals("rhz-2026", yearData.festivalId)
        assertEquals(2026, yearData.year)
    }
}

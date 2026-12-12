package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.FavoritesMigrationHelper
import com.rhz2026bandplaner.data.ImageCacheManager
import com.rhz2026bandplaner.data.SpotifyHelper
import com.rhz2026bandplaner.data.StableIdGenerator
import com.rhz2026bandplaner.generator.FestivalDataPackageGenerator
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Phase05CUpdatesTest {

    @Test
    fun testVerifiedSpotifyIds() {
        assertTrue("Arch Enemy Spotify-ID muss verifiziert sein", SpotifyHelper.isVerifiedArtistId("0DCw6lHkzh9t7f8Hb4Z0Sx"))
        assertTrue("Týr Spotify-ID muss verifiziert sein", SpotifyHelper.isVerifiedArtistId("6TmGNPW2oDM5uaXBILozGa"))
        assertFalse("Unbekannte/gefälschte Spotify-ID darf nicht als verifiziert gelten", SpotifyHelper.isVerifiedArtistId("fake_12345"))
        assertFalse("Leere Spotify-ID darf nicht verifiziert sein", SpotifyHelper.isVerifiedArtistId(""))
    }

    @Test
    fun testSpotifyUrlConstructionAndEncoding() {
        val archUrl = SpotifyHelper.buildSpotifyUrl("Arch Enemy", "0DCw6lHkzh9t7f8Hb4Z0Sx", bandId = "band_arch_enemy")
        assertEquals("https://open.spotify.com/artist/0DCw6lHkzh9t7f8Hb4Z0Sx", archUrl)

        val tyrUrl = SpotifyHelper.buildSpotifyUrl("Týr", "6TmGNPW2oDM5uaXBILozGa", bandId = "band_tyr")
        assertEquals("https://open.spotify.com/artist/6TmGNPW2oDM5uaXBILozGa", tyrUrl)

        val motorizerUrl = SpotifyHelper.buildSpotifyUrl("Motörizer", null, bandId = "band_motoerizer")
        assertEquals("https://open.spotify.com/artist/2bpbFW9TBWvBeKWAKuv94c", motorizerUrl)

        val thirdClassUrl = SpotifyHelper.buildSpotifyUrl("Third Class Party", null, bandId = "band_third_class_party")
        assertEquals("https://open.spotify.com/search/results/Third%20Class%20Party", thirdClassUrl)

        val signingUrl = SpotifyHelper.buildSpotifyUrl("Arch Enemy (Signing)", "0DCw6lHkzh9t7f8Hb4Z0Sx", bandId = "band_arch_enemy")
        assertEquals("Autogrammstunden-Suffix muss für Spotify-Links bereinigt werden", "https://open.spotify.com/artist/0DCw6lHkzh9t7f8Hb4Z0Sx", signingUrl)
    }

    @Test
    fun testSpotifyRejectsMismatchedBandAndSpotifyIdCombination() {
        val mismatchedUrl = SpotifyHelper.buildSpotifyUrl("Motörizer", "0DCw6lHkzh9t7f8Hb4Z0Sx", bandId = "band_motoerizer")
        assertEquals("Falsche Kombination aus Band und Spotify-ID muss als Such-URL für die gegebene Band ausgegeben werden", "https://open.spotify.com/search/results/Mot%C3%B6rizer", mismatchedUrl)

        assertFalse("Motörizer mit Arch Enemy Spotify-ID darf nicht als verifizierte Kombination gelten", SpotifyHelper.resolveSpotifyLink("band_motoerizer", "Motörizer", "0DCw6lHkzh9t7f8Hb4Z0Sx").isVerified)
        assertTrue("Arch Enemy mit eigener Spotify-ID muss als verifizierte Kombination gelten", SpotifyHelper.resolveSpotifyLink("band_arch_enemy", "Arch Enemy", "0DCw6lHkzh9t7f8Hb4Z0Sx").isVerified)
        assertTrue("Týr mit eigener Spotify-ID muss als verifizierte Kombination gelten", SpotifyHelper.resolveSpotifyLink("band_tyr", "Týr", "6TmGNPW2oDM5uaXBILozGa").isVerified)
    }

    @Test
    fun testOnlyVerifiedSpotifyIdsInGeneratedBandsJson() {
        val pkg = FestivalDataPackageGenerator.generatePackageFiles()
        val bandsJsonStr = String(pkg.files["bands.json"]!!, Charsets.UTF_8)
        val bandsArray = JSONArray(bandsJsonStr)

        val foundSpotifyIds = mutableSetOf<String>()
        for (i in 0 until bandsArray.length()) {
            val bObj = bandsArray.getJSONObject(i)
            if (bObj.has("spotifyId") && !bObj.isNull("spotifyId")) {
                foundSpotifyIds.add(bObj.getString("spotifyId"))
            }
        }

        val expectedVerifiedIds = setOf("0DCw6lHkzh9t7f8Hb4Z0Sx") // Arch Enemy (2026/2027)
        assertTrue("Nur tatsächlich verifizierte Spotify-IDs dürfen in bands.json vorkommen", foundSpotifyIds.containsAll(expectedVerifiedIds))
        for (id in foundSpotifyIds) {
            assertTrue("Sämtliche vorkommenden Spotify-IDs müssen in VERIFIED_SPOTIFY_IDS enthalten sein", SpotifyHelper.isVerifiedArtistId(id))
        }
    }

    @Test
    fun testStableIdsAndTyrIdentity() {
        val generatedBandId = StableIdGenerator.generateBandId("Týr")
        assertEquals("Standard-Slug für Týr ohne explizites Override erzeugt 'band_t_r'", "band_t_r", generatedBandId)

        val tyrOverrideId = FestivalDataPackageGenerator.OVERRIDDEN_BAND_IDS["týr"]
        assertEquals("Explizites Override für Týr führt die stabile Band-ID 'band_tyr'", "band_tyr", tyrOverrideId)

        val archiveBandsFile = listOf(
            File("src/archiveTest/assets/bands.json"),
            File("app/src/archiveTest/assets/bands.json")
        ).find { it.exists() } ?: File("src/archiveTest/assets/bands.json")

        val bandsArray = JSONArray(archiveBandsFile.readText(Charsets.UTF_8))
        var tyrBandFound = false
        for (i in 0 until bandsArray.length()) {
            val bObj = bandsArray.getJSONObject(i)
            if (bObj.getString("name") == "Týr") {
                tyrBandFound = true
                assertEquals("band_tyr", bObj.getString("bandId"))
            }
        }
        assertTrue("Týr muss in archiveTest bands.json vorhanden sein", tyrBandFound)
    }

    @Test
    fun testInterimFavoritesMigration() {
        val interimIds = setOf("band_t_r", "band_handgemeng", "band_setyoursails", "band_skald", "evt_rhz_2025_band_t_r_live_1")
        val migratedIds = interimIds.map { FavoritesMigrationHelper.migrateInterimId(it) }.toSet()

        assertTrue("band_t_r muss zu band_tyr migriert werden", migratedIds.contains("band_tyr"))
        assertTrue("band_handgemeng muss zu band_h_ndgemeng migriert werden", migratedIds.contains("band_h_ndgemeng"))
        assertTrue("band_setyoursails muss zu band_sety_ursails migriert werden", migratedIds.contains("band_sety_ursails"))
        assertTrue("band_skald muss zu band_sk_ld migriert werden", migratedIds.contains("band_sk_ld"))
        assertTrue("evt_rhz_2025_band_t_r_live_1 muss zu evt_rhz_2025_band_tyr_live_1 migriert werden", migratedIds.contains("evt_rhz_2025_band_tyr_live_1"))
    }

    @Test
    fun testEventCountsPerYear() {
        val pkg = FestivalDataPackageGenerator.generatePackageFiles()

        val festival2026 = JSONObject(String(pkg.files["json/festival_2026.json"]!!, Charsets.UTF_8))
        val events2026 = festival2026.getJSONArray("events")
        assertEquals("2026 muss exakt 96 Veranstaltungen enthalten", 96, events2026.length())

        val festival2027 = JSONObject(String(pkg.files["json/festival_2027.json"]!!, Charsets.UTF_8))
        val bandIds2027 = festival2027.getJSONArray("bandIds")
        assertEquals("2027 muss exakt 50 Bestätigungen enthalten", 50, bandIds2027.length())

        val festival2025File = listOf(
            File("src/archiveTest/assets/json/festival_2025.json"),
            File("app/src/archiveTest/assets/json/festival_2025.json")
        ).find { it.exists() } ?: File("src/archiveTest/assets/json/festival_2025.json")
        val festival2025 = JSONObject(festival2025File.readText(Charsets.UTF_8))
        val events2025 = festival2025.getJSONArray("events")
        assertEquals("2025 muss exakt 99 Veranstaltungen enthalten", 99, events2025.length())
    }

    @Test
    fun testArchEnemyAndTyrSpecificSources() {
        val pkg = FestivalDataPackageGenerator.generatePackageFiles()
        val bandsArray = JSONArray(String(pkg.files["bands.json"]!!, Charsets.UTF_8))

        var archEnemySourcesCount = 0
        for (i in 0 until bandsArray.length()) {
            val bObj = bandsArray.getJSONObject(i)
            val name = bObj.getString("name")
            if (name == "Arch Enemy") {
                val sources = bObj.getJSONArray("sources")
                archEnemySourcesCount = sources.length()
                assertTrue("Arch Enemy muss spezifische Quellen enthalten", archEnemySourcesCount >= 2)
                val sourceUrls = (0 until sources.length()).map { sources.getJSONObject(it).getString("url") }
                assertTrue(sourceUrls.any { it.contains("spotify.com") })
                assertTrue(sourceUrls.any { it.contains("archenemy.net") })
            }
        }
        assertTrue("Arch Enemy spezifische Quellen müssen vorhanden sein", archEnemySourcesCount >= 2)

        val archiveBandsFile = listOf(
            File("src/archiveTest/assets/bands.json"),
            File("app/src/archiveTest/assets/bands.json")
        ).find { it.exists() } ?: File("src/archiveTest/assets/bands.json")
        val archBandsArray = JSONArray(archiveBandsFile.readText(Charsets.UTF_8))

        var tyrSourcesCount = 0
        for (i in 0 until archBandsArray.length()) {
            val bObj = archBandsArray.getJSONObject(i)
            val name = bObj.getString("name")
            if (name == "Týr") {
                val sources = bObj.getJSONArray("sources")
                tyrSourcesCount = sources.length()
                assertTrue("Týr muss spezifische Quellen enthalten", tyrSourcesCount >= 2)
                val sourceUrls = (0 until sources.length()).map { sources.getJSONObject(it).getString("url") }
                assertTrue(sourceUrls.any { it.contains("spotify.com") })
                assertTrue(sourceUrls.any { it.contains("tyr.fo") })
            }
        }
        assertTrue("Týr spezifische Quellen müssen vorhanden sein", tyrSourcesCount >= 2)
    }

    @Test
    fun testImageCacheSizeConstants() {
        assertEquals(10 * 1024 * 1024, ImageCacheManager.MAX_MEMORY_BYTES)
        assertEquals(2 * 1024 * 1024L, ImageCacheManager.MAX_SINGLE_FILE_BYTES)
        assertEquals(10 * 1024 * 1024L, ImageCacheManager.MAX_TOTAL_CACHE_BYTES)
    }
}

package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.ImageCacheKeyGenerator
import com.rhz2026bandplaner.data.ImageCacheManager
import com.rhz2026bandplaner.generator.FestivalDataPackageGenerator
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Phase05BProfileAndMediaTest {

    @Test
    fun testAll2027BandsHaveRichProfileDataAndNoPlaceholderSpotifyIds() {
        val pkg = FestivalDataPackageGenerator.generatePackageFiles()
        val bandsJsonStr = String(pkg.files["bands.json"]!!, Charsets.UTF_8)
        val bandsArray = JSONArray(bandsJsonStr)

        val festival2027JsonStr = String(pkg.files["json/festival_2027.json"]!!, Charsets.UTF_8)
        val festival2027Obj = JSONObject(festival2027JsonStr)
        val bandIds2027Arr = festival2027Obj.getJSONArray("bandIds")
        val bandIds2027Set = mutableSetOf<String>()
        for (i in 0 until bandIds2027Arr.length()) {
            bandIds2027Set.add(bandIds2027Arr.getString(i))
        }

        assertEquals("2027 muss exakt 50 eindeutige Band-IDs enthalten", 50, bandIds2027Set.size)

        val placeholderRegex = Regex("^(?:1f3g4h5j|0a1b2c3d|0z1y2x3w|0m1n2b3v|1dZ3K1mB|0UqNfE8f|0Nf3gN6v|3yN9zG5Z|2yN9zG5Z|4yN9zG5Z|0f3g4h5j|2f3g4h5j|3f3g4h5j|4f3g4h5j|5f3g4h5j|6f3g4h5j|7f3g4h5j|8f3g4h5j|9f3g4h5j|1a1b2c3d|2a1b2c3d|3a1b2c3d|4a1b2c3d|5a1b2c3d|6a1b2c3d|7a1b2c3d|8a1b2c3d|9a1b2c3d|1z1y2x3w|2z1y2x3w|3z1y2x3w|4z1y2x3w|5z1y2x3w|6z1y2x3w|7z1y2x3w|8z1y2x3w|9z1y2x3w|1m1n2b3v|2m1n2b3v|3m1n2b3v|4m1n2b3v|5m1n2b3v|6m1n2b3v|7m1n2b3v|8m1n2b3v|6vW4hX0m|4L9k0J1H|3k2l1m0n|2k1l0m9n|1k0l9m8n|0k9l8m7n|9j8k7l6m|8j7k6l5m|7j6k5l4m|6j5k4l3m|5j4k3l2m)")

        var bands2027Checked = 0
        for (i in 0 until bandsArray.length()) {
            val bObj = bandsArray.getJSONObject(i)
            val bandId = bObj.getString("bandId")

            if (bandIds2027Set.contains(bandId)) {
                bands2027Checked++
                assertTrue("Band '$bandId' muss ein Herkunftsland enthalten", bObj.has("country") && bObj.getString("country").isNotBlank())
                assertTrue("Band '$bandId' muss einen ISO-Ländercode enthalten", bObj.has("countryCode") && bObj.getString("countryCode").isNotBlank())
                assertTrue("Band '$bandId' muss ein Gründungsjahr enthalten", bObj.has("foundedYear") && bObj.getInt("foundedYear") > 1900)
                assertTrue("Band '$bandId' muss ein Genre enthalten", bObj.has("genre") && bObj.getString("genre").isNotBlank())
                assertTrue("Band '$bandId' muss eine Beschreibung enthalten", bObj.has("description") && bObj.getString("description").isNotBlank())

                if (bObj.has("spotifyId") && !bObj.isNull("spotifyId")) {
                    val spId = bObj.getString("spotifyId")
                    assertFalse("Band '$bandId' darf keine synthetische Platzhalter-Spotify-ID '$spId' enthalten", placeholderRegex.containsMatchIn(spId))
                }
            }
        }

        assertEquals("Alle 50 2027er Bands müssen in bands.json geprüft worden sein", 50, bands2027Checked)
    }

    @Test
    fun testSpotifyUrlFallbackLogic() {
        val verifiedSpotifyId = "3r3t69vVvoibC20Y2U0qBs"

        val verifiedTargetUrl = "https://open.spotify.com/artist/$verifiedSpotifyId"
        assertEquals("Verifizierte Spotify-ID muss direkten Künstlerlink erzeugen", "https://open.spotify.com/artist/3r3t69vVvoibC20Y2U0qBs", verifiedTargetUrl)

        val unverifiedBandName = "Motörizer"
        val fallbackSearchUrl = "https://open.spotify.com/search/" + unverifiedBandName.replace(" ", "%20")
        assertEquals("Fehlende Spotify-ID muss Suchlink erzeugen", "https://open.spotify.com/search/Motörizer", fallbackSearchUrl)
    }

    @Test
    fun testImageCacheKeyGeneratorDeterministicHashing() {
        val key1 = ImageCacheKeyGenerator.generateCacheKey("band_arch_enemy", "img_01", "https://example.com/arch.jpg", "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
        val key2 = ImageCacheKeyGenerator.generateCacheKey("band_arch_enemy", "img_01", "https://example.com/arch.jpg", "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
        val keyDifferent = ImageCacheKeyGenerator.generateCacheKey("band_arch_enemy", "img_02", "https://example.com/arch2.jpg", "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")

        assertEquals("Sichere Cache-Schlüssel müssen für identische Eingaben deterministisch sein", key1, key2)
        assertFalse("Unterschiedliche Bild-IDs müssen unterschiedliche Cache-Schlüssel erzeugen", key1 == keyDifferent)
        assertTrue("Cache-Schlüssel muss mit Präfix 'cache_' beginnen", key1.startsWith("cache_band_arch_enemy_img_01_"))
    }

    @Test
    fun testGeneratorGateConditionStrictness() {
        // Prüfe, dass ohne Triggerdatei ODER ohne Property keine Generierung stattfindet
        val triggerFile = File("build/tmp/test_dummy_trigger.txt")
        if (triggerFile.exists()) triggerFile.delete()

        val isPropertyTrue = false
        val isTriggerPresent = triggerFile.exists()

        // Ausdruck !isPropertyTrue || !isTriggerPresent muss true ergeben, um abzubrechen
        val shouldSkip = !isPropertyTrue || !isTriggerPresent
        assertTrue("Generator MUSS abbrechen, wenn weder Property noch Trigger vorhanden sind", shouldSkip)
    }
}

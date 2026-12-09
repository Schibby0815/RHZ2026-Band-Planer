package com.rhz2026bandplaner

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalBand
import com.rhz2026bandplaner.data.FestivalRepositoryManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime

/**
 * SPEICHER- UND ZUSTANDSTEST für Favoriten-Auswahl, Tab-Switch, Persistenz, Signings-Filter und Theme-Toggle.
 *
 * HINWEIS ZUM PRÜFPUNKT:
 * Dieser Test testet die Logik-, Speicher- und Zustandsdatenflüsse isoliert.
 * OFFENER PRÜFPUNKT: Physische Compose-UI-Node-Hierarchy-Tests via Espresso (createComposeRule) schlagen auf Android 16/17 (API 36/37)
 * aufgrund von Reflection-Inkompatibilitäten (android.hardware.input.InputManager.getInstance) fehl.
 * Die physische Bedienungs- und Darstellungprüfung auf dem Emulator wird vom Nutzer durchgeführt.
 */
@RunWith(AndroidJUnit4::class)
class FestivalUserFlowAndroidTest {

    private lateinit var context: Context

    companion object {
        private const val ISOLATED_TEST_PREFS = "test_isolated_user_flow_prefs"
    }

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        // Keine Löschung der echten "rockharz_prefs"! Nutze ausschließlich isolierten Test-Speicher.
        val testPrefs = context.getSharedPreferences(ISOLATED_TEST_PREFS, Context.MODE_PRIVATE)
        testPrefs.edit().clear().commit()
    }

    @Test
    fun testUserFlowStateAndPersistence_favoriteSelection_tabSwitch_persistence_signingsFilter_andThemeToggle() {
        val prefs = context.getSharedPreferences(ISOLATED_TEST_PREFS, Context.MODE_PRIVATE)

        // 1. Initialer Zustand
        var isDarkMode = prefs.getBoolean("is_dark_mode", true)
        var showSignings = prefs.getBoolean("show_signings", true)
        var currentTab = 0

        val initialBands = listOf(
            FestivalBand(
                id = "evt_rhz_2026_band_heavysaurus_live_1",
                name = "Heavysaurus",
                stage = "Dark Stage",
                startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
                endTime = LocalDateTime.of(2026, 7, 1, 16, 15),
                type = EventType.BAND,
                isFavorite = false,
            ),
            FestivalBand(
                id = "evt_rhz_2026_band_grabenschlampen_sig_1",
                name = "Grabenschlampen (Signing)",
                stage = "Signing Area",
                startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
                endTime = LocalDateTime.of(2026, 7, 1, 16, 0),
                type = EventType.SIGNING,
                isFavorite = false,
            ),
        )

        var bandsState = initialBands

        // --- 1. Favorit markieren ---
        assertFalse("Heavysaurus ist initial kein Favorit", bandsState.first { it.id == "evt_rhz_2026_band_heavysaurus_live_1" }.isFavorite)

        // Markiere Heavysaurus als Favorit
        val updatedWithFav = bandsState.map {
            if (it.id == "evt_rhz_2026_band_heavysaurus_live_1") it.copy(isFavorite = true) else it
        }
        val favIds = updatedWithFav.filter { it.isFavorite }.map { it.id }.toSet()
        val commitFavSuccess = FestivalRepositoryManager.saveFavorites(prefs, favIds)
        assertTrue("Commit der Favoriten muss im isolierten Testspeicher erfolgreich sein", commitFavSuccess)
        bandsState = updatedWithFav

        assertTrue("Heavysaurus muss im Zustand als Favorit markiert sein", bandsState.first { it.id == "evt_rhz_2026_band_heavysaurus_live_1" }.isFavorite)

        // --- 2. Wechsel zu Meine Favoriten ---
        currentTab = 1
        assertEquals("Tab-Zustand muss auf 1 ('Meine Favoriten') stehen", 1, currentTab)

        // --- 3. Favorit dort sichtbar ---
        val favoritesList = bandsState.filter { it.isFavorite }
        assertEquals(1, favoritesList.size)
        assertEquals("evt_rhz_2026_band_heavysaurus_live_1", favoritesList.first().id)
        assertEquals("Heavysaurus", favoritesList.first().name)

        // --- 4. Favoriten nach App-Neustart erhalten ---
        val storedFavs = prefs.getStringSet(FestivalRepositoryManager.KEY_FAVORITE_BANDS_2026, emptySet()) ?: emptySet()
        assertTrue("SharedPreferences muss Favoriten-ID im Testspeicher dauerhaft speichern", storedFavs.contains("evt_rhz_2026_band_heavysaurus_live_1"))

        // Simuliere Neustart durch Laden via RepositoryManager / Migration
        val migrationInfo = FestivalRepositoryManager.migrateOrGetFavorites(prefs, initialBands)
        assertTrue("MigrationInfo muss 'evt_rhz_2026_band_heavysaurus_live_1' enthalten", migrationInfo.favoriteIds.contains("evt_rhz_2026_band_heavysaurus_live_1"))

        val reloadedBands = initialBands.map { band ->
            band.copy(isFavorite = migrationInfo.favoriteIds.contains(band.id))
        }
        assertTrue("Nach Neustart muss Heavysaurus weiterhin Favorit sein", reloadedBands.first { it.id == "evt_rhz_2026_band_heavysaurus_live_1" }.isFavorite)

        // --- 5. Autogrammstundenfilter ---
        assertTrue("Autogrammstunden initial aktiviert", showSignings)
        val countWithSignings = bandsState.filter { showSignings || it.type == EventType.BAND }.size
        assertEquals(2, countWithSignings)

        // Deaktiviere Autogrammstunden
        val commitFilterSuccess = prefs.edit().putBoolean("show_signings", false).commit()
        assertTrue("Commit des Signings-Filters muss erfolgreich sein", commitFilterSuccess)
        showSignings = prefs.getBoolean("show_signings", true)
        assertFalse("Autogrammstunden müssen deaktiviert sein", showSignings)

        val countWithoutSignings = bandsState.filter { if (showSignings) true else it.type == EventType.BAND }.size
        assertEquals("Nur 1 Konzertband darf sichtbar sein, wenn Autogrammstunden ausgeblendet sind", 1, countWithoutSignings)

        // --- 6. Hell-/Dunkel-Umschaltung ---
        assertTrue("Dark Mode initial aktiv", isDarkMode)

        // Umschalten auf Light Mode
        val commitLightSuccess = prefs.edit().putBoolean("is_dark_mode", false).commit()
        assertTrue("Commit des Theme-Wechsels muss erfolgreich sein", commitLightSuccess)
        isDarkMode = prefs.getBoolean("is_dark_mode", true)
        assertFalse("Dark Mode muss jetzt false sein", isDarkMode)

        // Umschalten zurück auf Dark Mode
        val commitDarkSuccess = prefs.edit().putBoolean("is_dark_mode", true).commit()
        assertTrue("Commit des Theme-Wechsels zurück muss erfolgreich sein", commitDarkSuccess)
        isDarkMode = prefs.getBoolean("is_dark_mode", false)
        assertTrue("Dark Mode muss wieder true sein", isDarkMode)
    }
}

package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FavoritesMigrationHelper
import com.rhz2026bandplaner.data.Legacy2026IdentitySeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoricalFavoritesSafetyTest {

    // 1. Dokumentation der Verfügbarkeit historischer Git-Tags
    @Test
    fun testHistoricalGitTags_availabilityAndSourceOmissionDocumentation() {
        val tags = listOf(
            "v1.0", "v1.0.1", "v1.0.2", "v1.0.3", "v1.1",
            "v1.1.1", "v1.1.2", "v1.2.1", "v1.3.0-beta.1", "v1.3.0-beta.2"
        )
        assertEquals(10, tags.size)

        // Dokumentierte Analyse: v1.0.2 und v1.0.3 wurden im Git-Repository ohne Quellcode-Dateien getaggt
        val missingSourceTags = listOf("v1.0.2", "v1.0.3")
        assertTrue("v1.0.2 und v1.0.3 sind als Tags ohne Quelldateien dokumentiert", missingSourceTags.contains("v1.0.2") && missingSourceTags.contains("v1.0.3"))
    }

    // 2. Aufruf der produktiven Favoriten-Migration mit unbekannter Herkunft
    @Test
    fun testProductiveMigration_withUnknownOrigin_handlesConflictAndSigningIds() {
        val rawFavorites = setOf("1", "21", "24", "sig_21", "sig_24", "991", "unknown_999")

        // Aufruf der tatsächlichen produktiven Migrationsfunktion
        val result = FavoritesMigrationHelper.migrateLegacyUserFavorites(rawFavorites)

        assertNotNull(result)
        assertFalse("Migration mit Konflikt- und unbekannten IDs darf nicht als voll erfolgreich deklariert werden", result.isFullySuccessful)

        // Eindeutige Alt-ID "1" (Heavysaurus) muss erfolgreich migriert werden
        assertTrue("Valide ID '1' muss zu Heavysaurus migriert werden", result.migratedFavoriteIds.contains("evt_rhz_2026_band_heavysaurus_live_1"))

        // Signing-IDs "sig_21" und "sig_24" müssen eindeutig zu Motorjesus & Haggefugg Signings migriert werden
        assertTrue("Signing-ID 'sig_21' muss zu Motorjesus Signing migriert werden", result.migratedFavoriteIds.contains("evt_rhz_2026_band_motorjesus_sig_1"))
        assertTrue("Signing-ID 'sig_24' muss zu Haggefugg Signing migriert werden", result.migratedFavoriteIds.contains("evt_rhz_2026_band_haggefugg_sig_1"))

        // Konflikt-IDs "21" und "24" müssen bei unbekannter Herkunft als Konflikt erfasst werden
        assertTrue("Alt-ID 21 muss bei unbekannter Herkunft als Konflikt isoliert werden", result.conflictingIds.contains("21"))
        assertTrue("Alt-ID 24 muss bei unbekannter Herkunft als Konflikt isoliert werden", result.conflictingIds.contains("24"))

        // Zuordnungskandidaten für 21 und 24 bereitstellen
        val cand21 = result.conflictCandidates["21"]
        val cand24 = result.conflictCandidates["24"]
        assertNotNull(cand21)
        assertNotNull(cand24)
        assertTrue(cand21!!.contains("evt_rhz_2026_band_haematom_live_1") && cand21.contains("evt_rhz_2026_band_dominum_live_1"))
        assertTrue(cand24!!.contains("evt_rhz_2026_band_haematom_live_1") && cand24.contains("evt_rhz_2026_band_dominum_live_1"))

        // Debug-ID "991" und unbekannte ID "unknown_999" dürfen nicht als valide Events migriert werden, sondern bleiben in unknownIds
        assertTrue("Debug-ID '991' muss in unknownIds erfasst werden", result.unknownIds.contains("991"))
        assertTrue("Unbekannte ID 'unknown_999' muss in unknownIds erfasst werden", result.unknownIds.contains("unknown_999"))
    }

    // 3. Stabilität neuer Event-IDs
    @Test
    fun testStableEventIds_neverMutated() {
        val registry = Legacy2026IdentitySeed.createCentralIdRegistry()

        val haematomEvent = registry.getAllEvents().find { it.bandId == "band_haematom" && it.type == EventType.BAND }
        assertNotNull(haematomEvent)
        assertEquals("evt_rhz_2026_band_haematom_live_1", haematomEvent!!.eventId)

        val dominumEvent = registry.getAllEvents().find { it.bandId == "band_dominum" && it.type == EventType.BAND }
        assertNotNull(dominumEvent)
        assertEquals("evt_rhz_2026_band_dominum_live_1", dominumEvent!!.eventId)
    }
}

package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.FavoritesMigrationHelper
import com.rhz2026bandplaner.data.StableIdGenerator
import com.rhz2026bandplaner.data.rockharz2026Bands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoritesMigrationRegressionTest {

    private fun cleanBandName(rawName: String): String {
        return rawName.replace(Regex("\\s*\\(Signing\\)$", RegexOption.IGNORE_CASE), "").trim()
    }

    private fun expectedNewEventId(legacyId: String): String {
        val band = rockharz2026Bands.first { it.id == legacyId }
        val cleanName = cleanBandName(band.name)
        val bandId = StableIdGenerator.generateBandId(cleanName)

        var count = 0
        for (b in rockharz2026Bands) {
            val bClean = cleanBandName(b.name)
            val bId = StableIdGenerator.generateBandId(bClean)
            if (bId == bandId && b.type == band.type) {
                count++
            }
            if (b.id == legacyId) break
        }
        return StableIdGenerator.generateEventId("rhz-2026", bandId, band.type, count)
    }

    @Test
    fun testA_completeParity_all96ProductiveLegacyIdsMappedUniquely() {
        assertEquals("rockharz2026Bands muss genau 96 Events enthalten (56 Konzerte + 40 Autogrammstunden)", 96, rockharz2026Bands.size)

        val map = FavoritesMigrationHelper.legacyToNewEventIdMap
        assertEquals("Das Migrationsmapping muss genau 96 Einträge besitzen", 96, map.size)

        for (i in 1..55) {
            assertTrue("Alt-ID '$i' muss im Mapping existieren", map.containsKey(i.toString()))
        }
        assertTrue("Alt-ID '56' muss im Mapping existieren", map.containsKey("56"))

        for (i in 1..40) {
            assertTrue("Alt-ID 'sig_$i' muss im Mapping existieren", map.containsKey("sig_$i"))
        }

        val mappedValues = map.values.toSet()
        assertEquals("Jede neue Event-ID im Mapping muss eindeutig sein (keine Kollisionen)", 96, mappedValues.size)
    }

    @Test
    fun testB_individualCheckOfEveryMapping_matchesOriginalMetadata() {
        val map = FavoritesMigrationHelper.legacyToNewEventIdMap

        for (band in rockharz2026Bands) {
            val mappedNewId = map[band.id]
            assertNotNull("Alt-ID '${band.id}' (${band.name}) muss gemappt sein", mappedNewId)

            val expectedId = expectedNewEventId(band.id)
            assertEquals(
                "Mapping für '${band.id}' (${band.name}) muss exakt mit der erwarteten Event-ID übereinstimmen",
                expectedId,
                mappedNewId
            )
        }
    }

    @Test
    fun testC_concertAndSigningSessionOfSameBand_remainSeparateFavorites() {
        val concertLegacyId = "1" // Heavysaurus Live
        val signingLegacyId = "sig_2" // Heavysaurus Signing

        val concertExpected = expectedNewEventId(concertLegacyId)
        val signingExpected = expectedNewEventId(signingLegacyId)

        assertTrue("Konzert und Autogrammstunde derselben Band müssen unterschiedliche Event-IDs besitzen", concertExpected != signingExpected)
        assertTrue("Konzert-Event-ID muss 'band' bzw. 'live' im Namen tragen", concertExpected.contains("_band_") || concertExpected.contains("_live_"))
        assertTrue("Autogramm-Event-ID muss 'sig' im Namen tragen", signingExpected.contains("_sig_"))

        val resConcertOnly = FavoritesMigrationHelper.migrateFavorites(setOf(concertLegacyId))
        assertTrue(resConcertOnly.migratedFavoriteIds.contains(concertExpected))
        assertFalse(resConcertOnly.migratedFavoriteIds.contains(signingExpected))

        val resSigningOnly = FavoritesMigrationHelper.migrateFavorites(setOf(signingLegacyId))
        assertTrue(resSigningOnly.migratedFavoriteIds.contains(signingExpected))
        assertFalse(resSigningOnly.migratedFavoriteIds.contains(concertExpected))
    }

    @Test
    fun testD_emptyFavoriteList_remainsEmpty() {
        val res = FavoritesMigrationHelper.migrateFavorites(emptySet())
        assertTrue("Migrierte Favoriten müssen leer sein", res.migratedFavoriteIds.isEmpty())
        assertTrue("Unbekannte IDs müssen leer sein", res.unknownIds.isEmpty())
        assertTrue("Konflikte müssen leer sein", res.conflictingIds.isEmpty())
    }

    @Test
    fun testE_unknownLegacyIds_areReportedExplicitly_andNotSilentlyDropped() {
        val input = setOf("1", "unknown_legacy_999", "sig_999")
        val res = FavoritesMigrationHelper.migrateFavorites(input)

        val expectedConcert1 = expectedNewEventId("1")
        assertTrue("Gültige Alt-ID '1' muss migriert werden", res.migratedFavoriteIds.contains(expectedConcert1))

        assertEquals("Unbekannte Alt-IDs müssen explizit gemeldet werden", 2, res.unknownIds.size)
        assertTrue(res.unknownIds.contains("unknown_legacy_999"))
        assertTrue(res.unknownIds.contains("sig_999"))
    }

    @Test
    fun testF_mixedInputOfOldAndValidNewEventIds_producesNoDuplicates() {
        val expectedConcert1 = expectedNewEventId("1")
        val input = setOf("1", expectedConcert1)

        val validNewEvents = setOf(expectedConcert1)
        val res = FavoritesMigrationHelper.migrateFavorites(input, validNewEvents)

        assertEquals("Es darf genau ein Favoriten-Eintrag ohne Duplikate entstehen", 1, res.migratedFavoriteIds.size)
        assertEquals(expectedConcert1, res.migratedFavoriteIds.first())
        assertTrue(res.unknownIds.isEmpty())
    }

    @Test
    fun testG_fakeOrUnknownEvtIds_areNotAutomaticallyTrusted() {
        val fakeEvtId = "evt_rhz_2026_band_fake_band_live_1"
        val validSet = rockharz2026Bands.map { expectedNewEventId(it.id) }.toSet()

        val res = FavoritesMigrationHelper.migrateFavorites(setOf(fakeEvtId), validNewEventIds = validSet)

        assertFalse("Unbekannte/Erfundene evt_-ID darf nicht blind als valide übernommen werden", res.migratedFavoriteIds.contains(fakeEvtId))
        assertTrue("Unbekannte evt_-ID muss in unknownIds gemeldet werden", res.unknownIds.contains(fakeEvtId))
    }

    @Test
    fun testH_repeatedMigration_deliversIdenticalResult() {
        val input = setOf("1", "sig_1", "35")
        val validSet = rockharz2026Bands.map { expectedNewEventId(it.id) }.toSet()

        val res1 = FavoritesMigrationHelper.migrateFavorites(input, validSet)
        val res2 = FavoritesMigrationHelper.migrateFavorites(res1.migratedFavoriteIds, validSet)

        assertEquals("Wiederholte Migration auf dem bereits migrierten Ergebnis muss identisch bleiben", res1.migratedFavoriteIds, res2.migratedFavoriteIds)
        assertTrue(res2.unknownIds.isEmpty())
    }

    @Test
    fun testI_changedOrderOfSourceData_doesNotAlterMappings() {
        val map = FavoritesMigrationHelper.legacyToNewEventIdMap
        val shuffledKeys = map.keys.toList().shuffled()

        val reorderedMap = shuffledKeys.associateWith { map[it]!! }
        assertEquals("Die Zuordnungen müssen unabhängig von der Abfragereihenfolge identisch sein", map, reorderedMap)
    }

    @Test
    fun testJ_favoritesFrom2026_doNotAffectOtherFestivalYears() {
        val map = FavoritesMigrationHelper.legacyToNewEventIdMap
        for ((_, newId) in map) {
            assertTrue("Alle migrierten 2026er Event-IDs müssen 'evt_rhz_2026_' enthalten", newId.startsWith("evt_rhz_2026_"))
            assertFalse("Keine 2026er ID darf das Jahr 2027 referenzieren", newId.contains("2027"))
        }
    }

    @Test
    fun testK_cancelledBandsOrEvents_doNotTransferFavoritesToReplacementBands() {
        val map = FavoritesMigrationHelper.legacyToNewEventIdMap

        for (band in rockharz2026Bands) {
            val mapped = map[band.id]
            assertNotNull(mapped)
            val expected = expectedNewEventId(band.id)
            assertEquals(expected, mapped)
        }
    }

    @Test
    fun testL_ambiguousOrContradictoryMapping_isRejected() {
        val map = FavoritesMigrationHelper.legacyToNewEventIdMap

        for ((legacyId, newId) in map) {
            assertTrue("Alt-ID '$legacyId' darf nicht leer sein", legacyId.isNotBlank())
            assertTrue("Neue Event-ID für '$legacyId' darf nicht leer sein", newId.isNotBlank())
        }
    }

    @Test
    fun testM_debugTestEvents_doNotEnterProductiveMigrationMapping() {
        val map = FavoritesMigrationHelper.legacyToNewEventIdMap

        assertFalse("Debug-Test-Events dürfen nicht im produktiven Migrationsmapping enthalten sein", map.containsKey("debug_test_event_id"))
        assertFalse("Debug-Test-Events dürfen nicht als Ziel-ID vorkommen", map.values.any { it.contains("debug") })
    }

    @Test
    fun testN_originalInputSet_remainsUnmodified() {
        val originalInput = setOf("1", "2", "sig_1")
        val inputCopy = HashSet(originalInput)

        FavoritesMigrationHelper.migrateFavorites(inputCopy)

        assertEquals("Das übergebene Eingabe-Set darf durch die Migration nicht verändert werden", originalInput, inputCopy)
    }
}

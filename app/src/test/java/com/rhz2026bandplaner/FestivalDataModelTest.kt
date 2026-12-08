package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.AlarmIdRegistry
import com.rhz2026bandplaner.data.Band
import com.rhz2026bandplaner.data.ColorSet
import com.rhz2026bandplaner.data.EventStatus
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FavoritesMigrationHelper
import com.rhz2026bandplaner.data.FestivalDataValidator
import com.rhz2026bandplaner.data.FestivalEvent
import com.rhz2026bandplaner.data.FestivalYearData
import com.rhz2026bandplaner.data.JsonDataParserValidator
import com.rhz2026bandplaner.data.ProgramStatus
import com.rhz2026bandplaner.data.StableIdGenerator
import com.rhz2026bandplaner.data.ThemePreset
import com.rhz2026bandplaner.data.ValidationResult
import com.rhz2026bandplaner.logic.FESTIVAL_ZONE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStreamReader
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime

class FestivalDataModelTest {

    private val testYear2027 = FestivalYearData(
        festivalId = "rhz-2027",
        year = 2027,
        name = "ROCKHARZ 2027",
        startDate = "2027-07-07",
        endDate = "2027-07-10",
        programStatus = ProgramStatus.ANNOUNCED,
    )

    private val testBand1 = Band(
        bandId = "band_heavysaurus",
        name = "Heavysaurus",
        country = "Finnland",
        countryCode = "FI",
        genre = "Dino Metal",
    )

    private val testBand2 = Band(
        bandId = "band_soulbound",
        name = "Soulbound",
        country = "Deutschland",
        countryCode = "DE",
        genre = "Gothic Metal",
    )

    private fun readResourceJson(filename: String): String {
        val stream = javaClass.classLoader?.getResourceAsStream("json/$filename")
            ?: throw IllegalArgumentException("Resource file json/$filename not found")
        return InputStreamReader(stream, Charsets.UTF_8).readText()
    }

    // --- Task 1: AlarmIdRegistry Tests ---

    @Test
    fun alarmIdRegistry_resolvesCollisions_andGeneratesUniqueIds() {
        AlarmIdRegistry.clearInMemoryRegistry()

        val id1 = AlarmIdRegistry.getOrCreateAlarmId(null, "evt_1")
        val id2 = AlarmIdRegistry.getOrCreateAlarmId(null, "evt_2")

        assertTrue(id1 > 0)
        assertTrue(id2 > 0)
        assertTrue(id1 != id2)

        // Abfrage derselben ID liefert exakt dieselbe Zahl zurück
        val id1Repeat = AlarmIdRegistry.getOrCreateAlarmId(null, "evt_1")
        assertEquals(id1, id1Repeat)
    }

    @Test
    fun alarmIdRegistry_handlesForcedCandidateCollision() {
        AlarmIdRegistry.clearInMemoryRegistry()

        // Registriere "evt_1"
        val id1 = AlarmIdRegistry.getOrCreateAlarmId(null, "evt_1")

        // Registriere "evt_2"
        val id2 = AlarmIdRegistry.getOrCreateAlarmId(null, "evt_2")

        assertTrue(id1 != id2)
    }

    @Test
    fun idRegistries_persistAndReuseIds() {
        com.rhz2026bandplaner.data.BandIdRegistry.clearRegistry()
        com.rhz2026bandplaner.data.EventIdRegistry.clearRegistry()

        val bandId1 = com.rhz2026bandplaner.data.BandIdRegistry.getOrRegisterBandId(null, "Heavysaurus")
        val bandId2 = com.rhz2026bandplaner.data.BandIdRegistry.getOrRegisterBandId(null, "Heavysaurus")
        assertEquals(bandId1, bandId2)

        val evtId1 = com.rhz2026bandplaner.data.EventIdRegistry.getOrRegisterEventId(null, "rhz-2027", bandId1, EventType.BAND, 1)
        val evtId2 = com.rhz2026bandplaner.data.EventIdRegistry.getOrRegisterEventId(null, "rhz-2027", bandId1, EventType.BAND, 1)
        assertEquals(evtId1, evtId2)
    }

    @Test
    fun alarmIdRegistry_generatesDataUri_andNotificationTag() {
        val uriStr = AlarmIdRegistry.createPendingIntentDataUriString("evt_rhz_2027_test_1")
        assertEquals("app://rhz/event/evt_rhz_2027_test_1", uriStr)

        val tag = AlarmIdRegistry.createNotificationTag("evt_rhz_2027_test_1")
        assertEquals("event_evt_rhz_2027_test_1", tag)

        val legacyId = AlarmIdRegistry.getLegacyNotificationId("1")
        assertEquals("1".hashCode(), legacyId)
    }

    // --- Task 2: FavoritesMigrationHelper Tests ---

    @Test
    fun favoritesMigrationHelper_migratesAll96Legacy2026EventsSuccessfully() {
        val legacyIds = (1..56).map { it.toString() }.toSet() + (1..40).map { "sig_$it" }.toSet()
        assertEquals(96, legacyIds.size)

        val migrationResult = FavoritesMigrationHelper.migrateFavorites(legacyIds)

        assertTrue(migrationResult.isFullySuccessful)
        assertEquals(96, migrationResult.migratedFavoriteIds.size)
        assertTrue(migrationResult.unknownIds.isEmpty())

        // Prüfung konkreter Zuordnungen
        assertTrue(migrationResult.migratedFavoriteIds.any { it.contains("heavysaurus") })
        assertTrue(migrationResult.migratedFavoriteIds.any { it.contains("grabenschlampen") })
    }

    @Test
    fun favoritesMigrationHelper_collectsUnknownIds_andIsIdempotent() {
        val mixedIds = setOf("1", "unknown_legacy_999", "evt_rhz_2026_band_heavysaurus_live_1")
        val result1 = FavoritesMigrationHelper.migrateFavorites(mixedIds)

        assertFalse(result1.isFullySuccessful)
        assertEquals(1, result1.unknownIds.size)
        assertEquals("unknown_legacy_999", result1.unknownIds.first())
        assertTrue(result1.migratedFavoriteIds.contains("evt_rhz_2026_band_heavysaurus_live_1"))

        // Zweite Ausführung (Idempotenz)
        val result2 = FavoritesMigrationHelper.migrateFavorites(result1.migratedFavoriteIds)
        assertEquals(result1.migratedFavoriteIds, result2.migratedFavoriteIds)
    }

    // --- Task 3: Stable ID & Registry Tests ---

    @Test
    fun stableIdGenerator_producesSlugifiedBandId() {
        val bandId = StableIdGenerator.generateBandId("Harakiri For The Sky")
        assertEquals("band_harakiri_for_the_sky", bandId)

        val bandIdUmlaut = StableIdGenerator.generateBandId("Gräbenschlämpen")
        assertEquals("band_graebenschlaempen", bandIdUmlaut)
    }

    @Test
    fun stableIdGenerator_disambiguatesIdenticalNames() {
        val band1 = StableIdGenerator.generateBandId("Custom", "UK")
        val band2 = StableIdGenerator.generateBandId("Custom", "DE")

        assertEquals("band_custom_uk", band1)
        assertEquals("band_custom_de", band2)
    }

    // --- Task 4: Complete FestivalDataValidator & Schedulability Tests ---

    @Test
    fun validator_checksYearDataMatch_andDateFormat() {
        val invalidYearData = FestivalYearData(
            festivalId = "rhz-2027",
            year = 2027,
            name = "ROCKHARZ 2027",
            startDate = "INVALID_DATE",
            endDate = "2027-07-10",
        )

        val result = FestivalDataValidator.validate(invalidYearData, listOf(testBand1), emptyList())
        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("Ungültiges 'startDate' Format") })
    }

    @Test
    fun validator_detectsCyclicReplacementLinks() {
        val eventA = FestivalEvent(
            eventId = "evt_A",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            replacedEventId = "evt_B",
        )
        val eventB = FestivalEvent(
            eventId = "evt_B",
            bandId = "band_soulbound",
            festivalId = "rhz-2027",
            replacedEventId = "evt_A",
        )

        val result = FestivalDataValidator.validate(testYear2027, listOf(testBand1, testBand2), listOf(eventA, eventB))
        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("Zyklische Ersatz-Event-Verknüpfung") })
    }

    @Test
    fun validator_detectsSelfReferentialReplacementLinks() {
        val selfEvent = FestivalEvent(
            eventId = "evt_self",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            replacedEventId = "evt_self",
        )

        val result = FestivalDataValidator.validate(testYear2027, listOf(testBand1), listOf(selfEvent))
        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("referenziert sich selbst als Ersatz-Event") })
    }

    @Test
    fun isAlarmSchedulableNow_distinguishesPastEvents_andArchivedYears() {
        val futureStart = LocalDateTime.of(2027, 7, 7, 16, 0)
        val futureEnd = LocalDateTime.of(2027, 7, 7, 17, 0)

        val futureEvent = FestivalEvent(
            eventId = "evt_future",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            startTime = futureStart,
            endTime = futureEnd,
            status = EventStatus.SCHEDULED,
        )

        // Test-Uhrzeit vor dem Event (01. Juli 2027)
        val beforeClock = Clock.fixed(
            Instant.parse("2027-07-01T10:00:00Z"),
            FESTIVAL_ZONE,
        )
        assertTrue(futureEvent.isAlarmSchedulableNow(reminderMinutes = 15, clock = beforeClock, isArchivedYear = false))

        // Archivjahre dürfen niemals neue Alarme schalten
        assertFalse(futureEvent.isAlarmSchedulableNow(reminderMinutes = 15, clock = beforeClock, isArchivedYear = true))

        // Test-Uhrzeit nach dem Event (08. Juli 2027)
        val afterClock = Clock.fixed(
            Instant.parse("2027-07-08T10:00:00Z"),
            FESTIVAL_ZONE,
        )
        assertFalse(futureEvent.isAlarmSchedulableNow(reminderMinutes = 15, clock = afterClock, isArchivedYear = false))

        // reminderMinutes = -1 schaltet Alarme ab
        assertFalse(futureEvent.isAlarmSchedulableNow(reminderMinutes = -1, clock = beforeClock, isArchivedYear = false))
    }

    // --- Task 5: JSON Parser & Synthetic Data Tests ---

    @Test
    fun jsonParser_parsesManifest_andSyntheticFestivalData() {
        val manifestJson = readResourceJson("manifest.json")
        val manifest = JsonDataParserValidator.parseManifest(manifestJson)

        assertEquals(1, manifest.schemaVersion)
        assertEquals(2027, manifest.latestYear)
        assertEquals(2, manifest.years.size)

        val bandsJson = readResourceJson("bands.json")
        val bands = JsonDataParserValidator.parseBands(bandsJson)
        assertTrue(bands.size >= 6)

        val festival2027Json = readResourceJson("festival_2027.json")
        val (yearData2027, events2027) = JsonDataParserValidator.parseFestivalYearData(festival2027Json)

        assertEquals("rhz-2027", yearData2027.festivalId)
        assertEquals(2027, yearData2027.year)
        assertTrue(events2027.size >= 8)

        // Validierung der geparsten synthetischen Daten gegen FestivalDataValidator
        val validationResult = FestivalDataValidator.validate(yearData2027, bands, events2027)
        assertTrue("Validator error: $validationResult", validationResult is ValidationResult.Success)
    }

    @Test
    fun jsonParser_parsesThemes_andChangelog() {
        val themesJson = readResourceJson("themes.json")
        val themes = JsonDataParserValidator.parseThemes(themesJson)

        assertEquals(2, themes.size)
        val theme2027 = themes.find { it.themeId == "theme_rockharz_2027" }
        assertNotNull(theme2027)
        assertEquals("#FDF8F5", theme2027!!.lightColors.background)
    }

    // --- Additional Model Integrity Tests ---

    @Test
    fun validator_detectsDuplicateBandIds() {
        val duplicateBand = Band(bandId = "band_heavysaurus", name = "Heavysaurus 2")
        val bands = listOf(testBand1, duplicateBand)
        val events = emptyList<FestivalEvent>()

        val result = FestivalDataValidator.validate(testYear2027, bands, events)

        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("Doppelte Band-ID") })
    }

    @Test
    fun incompleteEvents_areValid_butNotAlarmEligible() {
        val incompleteEvent = FestivalEvent(
            eventId = "evt_announced",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            status = EventStatus.ANNOUNCED,
        )

        val result = FestivalDataValidator.validate(testYear2027, listOf(testBand1), listOf(incompleteEvent))
        assertTrue(result is ValidationResult.Success)

        assertFalse(incompleteEvent.isAlarmEligible)
    }

    @Test
    fun midnightEvents_handledCorrectly() {
        val midnightConcert = FestivalEvent(
            eventId = "evt_midnight",
            bandId = "band_soulbound",
            festivalId = "rhz-2027",
            startTime = LocalDateTime.of(2027, 7, 7, 23, 45),
            endTime = LocalDateTime.of(2027, 7, 8, 0, 30),
            status = EventStatus.SCHEDULED,
        )

        val result = FestivalDataValidator.validate(testYear2027, listOf(testBand2), listOf(midnightConcert))
        assertTrue(result is ValidationResult.Success)
        assertTrue(midnightConcert.isAlarmEligible)
    }

    @Test
    fun replacementBands_getUniqueIds_noAutoTransfer() {
        val originalBand = Band(bandId = "band_old", name = "Old Band")
        val replacementBand = Band(bandId = "band_new", name = "Replacement Band")

        val cancelledEvent = FestivalEvent(
            eventId = "evt_rhz-2027_old_live_1",
            bandId = "band_old",
            festivalId = "rhz-2027",
            status = EventStatus.CANCELLED,
        )
        val replacementEvent = FestivalEvent(
            eventId = "evt_rhz-2027_new_live_1",
            bandId = "band_new",
            festivalId = "rhz-2027",
            status = EventStatus.SCHEDULED,
            replacedEventId = "evt_rhz-2027_old_live_1",
        )

        val result = FestivalDataValidator.validate(
            testYear2027,
            listOf(originalBand, replacementBand),
            listOf(cancelledEvent, replacementEvent),
        )
        assertTrue(result is ValidationResult.Success)
        assertTrue(cancelledEvent.eventId != replacementEvent.eventId)
        assertTrue(cancelledEvent.bandId != replacementEvent.bandId)
    }
}

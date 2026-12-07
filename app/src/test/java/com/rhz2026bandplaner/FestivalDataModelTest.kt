package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.Band
import com.rhz2026bandplaner.data.EventStatus
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FavoritesMigrationHelper
import com.rhz2026bandplaner.data.FestivalDataValidator
import com.rhz2026bandplaner.data.FestivalEvent
import com.rhz2026bandplaner.data.FestivalYearData
import com.rhz2026bandplaner.data.ProgramStatus
import com.rhz2026bandplaner.data.StableIdGenerator
import com.rhz2026bandplaner.data.ValidationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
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

    @Test
    fun stableIdGenerator_createsCollisionSafeNotificationId() {
        val id1 = StableIdGenerator.generateNotificationId("evt_rhz-2026_band_heavysaurus_live_1")
        val id2 = StableIdGenerator.generateNotificationId("evt_rhz-2026_band_soulbound_live_1")

        assertTrue(id1 > 0)
        assertTrue(id2 > 0)
        assertTrue(id1 != id2)
    }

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
    fun validator_detectsDuplicateEventIds() {
        val event1 = FestivalEvent(
            eventId = "evt_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
        )
        val event2 = FestivalEvent(
            eventId = "evt_1",
            bandId = "band_soulbound",
            festivalId = "rhz-2027",
        )

        val result = FestivalDataValidator.validate(testYear2027, listOf(testBand1, testBand2), listOf(event1, event2))

        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("Doppelte Event-ID") })
    }

    @Test
    fun validator_detectsInvalidBandReferenceInEvent() {
        val eventWithInvalidBand = FestivalEvent(
            eventId = "evt_1",
            bandId = "non_existent_band",
            festivalId = "rhz-2027",
        )

        val result = FestivalDataValidator.validate(testYear2027, listOf(testBand1), listOf(eventWithInvalidBand))

        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("referenziert eine nicht existierende Band-ID") })
    }

    @Test
    fun validator_detectsInvalidStartEndTimes() {
        val invalidTimeEvent = FestivalEvent(
            eventId = "evt_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            startTime = LocalDateTime.of(2027, 7, 7, 16, 0),
            endTime = LocalDateTime.of(2027, 7, 7, 15, 0), // Ende vor Start!
        )

        val result = FestivalDataValidator.validate(testYear2027, listOf(testBand1), listOf(invalidTimeEvent))

        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("Endzeit") && it.contains("nach der Startzeit") })
    }

    @Test
    fun incompleteEvents_areValid_butNotAlarmEligible() {
        // Event ohne Datum & Uhrzeit
        val incompleteEvent = FestivalEvent(
            eventId = "evt_announced",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            status = EventStatus.ANNOUNCED,
        )

        val result = FestivalDataValidator.validate(testYear2027, listOf(testBand1), listOf(incompleteEvent))
        assertTrue(result is ValidationResult.Success)

        // Event ohne Zeiten darf NIEMALS alarmfähig sein
        assertFalse(incompleteEvent.isAlarmEligible)
    }

    @Test
    fun cancelledEvents_areNotAlarmEligible() {
        val cancelledEvent = FestivalEvent(
            eventId = "evt_cancelled",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            startTime = LocalDateTime.of(2027, 7, 7, 15, 0),
            endTime = LocalDateTime.of(2027, 7, 7, 16, 0),
            status = EventStatus.CANCELLED,
        )

        assertFalse(cancelledEvent.isAlarmEligible)
    }

    @Test
    fun multipleEventsForSameBand_haveDistinctEventIds() {
        val concert = FestivalEvent(
            eventId = StableIdGenerator.generateEventId("rhz-2027", "band_heavysaurus", EventType.BAND, 1),
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            type = EventType.BAND,
        )
        val signing = FestivalEvent(
            eventId = StableIdGenerator.generateEventId("rhz-2027", "band_heavysaurus", EventType.SIGNING, 1),
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            type = EventType.SIGNING,
        )

        assertEquals("evt_rhz_2027_band_heavysaurus_live_1", concert.eventId)
        assertEquals("evt_rhz_2027_band_heavysaurus_sig_1", signing.eventId)
        assertTrue(concert.eventId != signing.eventId)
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
    fun missingInformation_remainsNullOrEmpty() {
        val minimalBand = Band(
            bandId = "band_minimal",
            name = "Minimal Band",
        )

        assertNull(minimalBand.country)
        assertNull(minimalBand.genre)
        assertNull(minimalBand.foundedYear)
        assertNull(minimalBand.description)
        assertTrue(minimalBand.images.isEmpty())
        assertTrue(minimalBand.sources.isEmpty())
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

    @Test
    fun favoritesMigrationHelper_mapsLegacy2026IdsCorrectly() {
        val legacyIds = setOf("1", "sig_1", "999") // 1=Heavysaurus, sig_1=Grabenschlampen Signing
        val migrated = FavoritesMigrationHelper.migrateFavorites(legacyIds)

        assertNotNull(migrated)
        // Alt-ID "1" wird zu "evt_rhz-2026_band_heavysaurus_live_1"
        assertTrue(migrated.any { it.contains("heavysaurus") })
        // Alt-ID "sig_1" wird zu "evt_rhz-2026_band_grabenschlampen_sig_1"
        assertTrue(migrated.any { it.contains("grabenschlampen") })
    }
}

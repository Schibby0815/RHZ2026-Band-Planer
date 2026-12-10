package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.Band
import com.rhz2026bandplaner.data.CentralIdRegistry
import com.rhz2026bandplaner.data.ColorSet
import com.rhz2026bandplaner.data.EventStatus
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalDataValidator
import com.rhz2026bandplaner.data.FestivalEvent
import com.rhz2026bandplaner.data.FestivalYearData
import com.rhz2026bandplaner.data.Legacy2026IdentitySeed
import com.rhz2026bandplaner.data.ProgramStatus
import com.rhz2026bandplaner.data.ThemePreset
import com.rhz2026bandplaner.data.ValidationResult
import com.rhz2026bandplaner.data.rockharz2026Bands
import com.rhz2026bandplaner.logic.FESTIVAL_ZONE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class FestivalDataValidatorRegressionTest {

    private val seedRegistry: CentralIdRegistry by lazy {
        Legacy2026IdentitySeed.createCentralIdRegistry()
    }

    private val complete2026Bands: List<Band> by lazy {
        seedRegistry.getAllBands().map { regBand ->
            Band(
                bandId = regBand.bandId,
                name = regBand.canonicalName,
                countryCode = regBand.countryCode
            )
        }
    }

    private val complete2026Events: List<FestivalEvent> by lazy {
        val regEventsMap = seedRegistry.getAllEvents().associateBy { it.eventId }
        rockharz2026Bands.map { origBand ->
            val mappedEventId = Legacy2026IdentitySeed.LEGACY_TO_NEW_EVENT_ID_MAP[origBand.id]!!
            val regEvent = regEventsMap[mappedEventId]!!
            val startTime = origBand.startTime!!
            val derivedDayDate = if (startTime.hour < FestivalDataValidator.FESTIVAL_DAY_BOUNDARY_HOUR) {
                startTime.toLocalDate().minusDays(1).toString()
            } else {
                startTime.toLocalDate().toString()
            }
            FestivalEvent(
                eventId = regEvent.eventId,
                bandId = regEvent.bandId,
                festivalId = regEvent.festivalId,
                type = regEvent.type,
                dayDate = derivedDayDate,
                startTime = startTime,
                endTime = origBand.endTime!!,
                stage = origBand.stage,
                status = EventStatus.SCHEDULED
            )
        }
    }

    private val validYear2026 = FestivalYearData(
        festivalId = "rhz-2026",
        year = 2026,
        name = "ROCKHARZ 2026",
        startDate = "2026-07-01",
        endDate = "2026-07-04",
        programStatus = ProgramStatus.FULL_RUNNING_ORDER,
        bandIds = complete2026Bands.map { it.bandId },
        eventIds = complete2026Events.map { it.eventId },
    )

    private val sampleLightColors = ColorSet(
        background = "#FFFFFF",
        surface = "#F5F5F5",
        primaryText = "#000000",
        secondaryText = "#666666",
        accent = "#FF5722",
        warning = "#FFC107",
        error = "#F44336"
    )

    private val sampleDarkColors = ColorSet(
        background = "#121212",
        surface = "#1E1E1E",
        primaryText = "#FFFFFF",
        secondaryText = "#AAAAAA",
        accent = "#FF7043",
        warning = "#FFD54F",
        error = "#E57373"
    )

    private val sampleThemePreset = ThemePreset(
        themeId = "theme_rockharz_2026",
        name = "ROCKHARZ 2026 Theme",
        festivalYearRef = 2026,
        lightColors = sampleLightColors,
        darkColors = sampleDarkColors
    )

    // --- Kategorie A: Festivaljahr und Datumsangaben ---

    @Test
    fun testA1_valid2026RealData_passesValidationWithNoErrors() {
        assertEquals("Sollte exakt 58 Künstleridentitäten enthalten", 58, complete2026Bands.size)
        assertEquals("Sollte exakt 96 Event-Identitäten enthalten", 96, complete2026Events.size)

        val result = FestivalDataValidator.validate(validYear2026, complete2026Bands, complete2026Events, registry = seedRegistry, strictMode = true)
        assertTrue("Vollständiger echter 2026er Datensatz muss auch im strictMode fehlerfrei validieren: $result", result is ValidationResult.Success)
    }

    @Test
    fun testA2_mismatchedFestivalIdAndYear_returnsWarningOrError() {
        val yearData = validYear2026.copy(festivalId = "rhz-2027", year = 2026)
        val result = FestivalDataValidator.validate(yearData, complete2026Bands, complete2026Events)

        if (result is ValidationResult.Error) {
            assertTrue(result.errors.any { it.contains("rhz-2027") || it.contains("2026") })
        } else if (result is ValidationResult.Success) {
            assertTrue("Warnung für nicht zusammenpassende festivalId/year erwartet", result.warnings.any { it.contains("rhz-2027") })
        }
    }

    @Test
    fun testA3_invalidTimeZone_returnsError() {
        val yearData = validYear2026.copy(timeZone = "Invalid/TimeZone_Name")
        val result = FestivalDataValidator.validate(yearData, complete2026Bands, complete2026Events)

        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue("Fehlermeldung für ungültige Zeitzone erwartet", errors.any { it.contains("Ungültige Zeitzone") })
    }

    @Test
    fun testA4_endDateBeforeStartDate_returnsError() {
        val yearData = validYear2026.copy(startDate = "2026-07-05", endDate = "2026-07-01")
        val result = FestivalDataValidator.validate(yearData, complete2026Bands, complete2026Events)

        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue("Fehlermeldung für endDate vor startDate erwartet", errors.any { it.contains("liegt vor") })
    }

    @Test
    fun testA5_eventOutsideFestivalDateRange_returnsError() {
        val band = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
        val outsideEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_heavysaurus_live_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            startTime = LocalDateTime.of(2026, 8, 15, 15, 0),
            endTime = LocalDateTime.of(2026, 8, 15, 16, 0)
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(outsideEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(outsideEvent))
        assertTrue("Veranstaltung weit außerhalb des Festivalzeitraums muss als Fehler erkannt werden", result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue("Fehler bezüglich des Festivalzeitraums erwartet", errors.any { it.contains("Festivalzeitraums") || it.contains("Startzeit") || it.contains("Festivalendegrenze") })
    }

    @Test
    fun testA6_postMidnightEventBeforeDayBoundary0600_isAccepted() {
        val band = Band(bandId = "band_soen", name = "Soen")
        val postMidnightEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_soen_live_1",
            bandId = "band_soen",
            festivalId = "rhz-2026",
            dayDate = "2026-07-04",
            startTime = LocalDateTime.of(2026, 7, 5, 5, 0),
            endTime = LocalDateTime.of(2026, 7, 5, 5, 59),
            stage = "Dark Stage"
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_soen"),
            eventIds = listOf(postMidnightEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(postMidnightEvent))
        assertTrue("Auftritt vor 06:00 Uhr morgens am Sonntag nach Festivalende muss akzeptiert werden", result is ValidationResult.Success)
    }

    @Test
    fun testA6b_eventStartingAt0559AndEndingAt0600_isAccepted() {
        val band = Band(bandId = "band_soen", name = "Soen")
        val edgeEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_soen_live_1",
            bandId = "band_soen",
            festivalId = "rhz-2026",
            dayDate = "2026-07-04",
            startTime = LocalDateTime.of(2026, 7, 5, 5, 59),
            endTime = LocalDateTime.of(2026, 7, 5, 6, 0),
            stage = "Dark Stage"
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_soen"),
            eventIds = listOf(edgeEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(edgeEvent))
        assertTrue("Auftritt von 05:59 bis punktgenau 06:00 Uhr muss zugelassen werden", result is ValidationResult.Success)
    }

    @Test
    fun testA7a_eventStartingAtExactly0600_returnsError() {
        val band = Band(bandId = "band_soen", name = "Soen")
        val boundaryEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_soen_live_1",
            bandId = "band_soen",
            festivalId = "rhz-2026",
            dayDate = "2026-07-04",
            startTime = LocalDateTime.of(2026, 7, 5, 6, 0),
            endTime = LocalDateTime.of(2026, 7, 5, 7, 0),
            stage = "Dark Stage"
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_soen"),
            eventIds = listOf(boundaryEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(boundaryEvent))
        assertTrue("Auftritt ab exakt 06:00 Uhr morgens am Tag nach Festivalende muss abgelehnt werden", result is ValidationResult.Error)
    }

    @Test
    fun testA7b_eventStartingAt0601_returnsError() {
        val band = Band(bandId = "band_soen", name = "Soen")
        val pastBoundaryEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_soen_live_1",
            bandId = "band_soen",
            festivalId = "rhz-2026",
            dayDate = "2026-07-04",
            startTime = LocalDateTime.of(2026, 7, 5, 6, 1),
            endTime = LocalDateTime.of(2026, 7, 5, 7, 0),
            stage = "Dark Stage"
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_soen"),
            eventIds = listOf(pastBoundaryEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(pastBoundaryEvent))
        assertTrue("Auftritt um 06:01 Uhr morgens muss abgelehnt werden", result is ValidationResult.Error)
    }

    @Test
    fun testA8_eventEndingPastDayBoundary_returnsError() {
        val band = Band(bandId = "band_soen", name = "Soen")
        val overrunningEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_soen_live_1",
            bandId = "band_soen",
            festivalId = "rhz-2026",
            dayDate = "2026-07-04",
            startTime = LocalDateTime.of(2026, 7, 5, 5, 30),
            endTime = LocalDateTime.of(2026, 7, 5, 6, 15),
            stage = "Dark Stage"
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_soen"),
            eventIds = listOf(overrunningEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(overrunningEvent))
        assertTrue("Auftritt, der über 06:00 Uhr hinausreicht, muss abgelehnt werden", result is ValidationResult.Error)
    }

    @Test
    fun testA9_individualMissingTimes_independentlyChecked() {
        val band = Band(bandId = "band_test", name = "Test Band")
        val invalidStartTimeEvent = FestivalEvent(
            eventId = "evt_invalid_start",
            bandId = "band_test",
            festivalId = "rhz-2026",
            startTime = LocalDateTime.of(2026, 6, 30, 20, 0),
            endTime = null
        )

        val yearData = validYear2026.copy(
            programStatus = ProgramStatus.PARTIALLY_SCHEDULED,
            bandIds = listOf("band_test"),
            eventIds = listOf(invalidStartTimeEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(invalidStartTimeEvent))
        assertTrue("Vorlesende Startzeit vor Festivalbeginn muss unabhängig von Endzeit abgelehnt werden", result is ValidationResult.Error)
    }

    @Test
    fun testA10_oneKnownFestivalDateBoundary() {
        val band = Band(bandId = "band_test", name = "Test Band")
        val eventBeforeStart = FestivalEvent(
            eventId = "evt_before_start",
            bandId = "band_test",
            festivalId = "rhz-2026",
            startTime = LocalDateTime.of(2026, 6, 30, 23, 0),
            endTime = LocalDateTime.of(2026, 6, 30, 23, 59)
        )

        val yearDataWithOnlyStart = validYear2026.copy(
            startDate = "2026-07-01",
            endDate = null,
            programStatus = ProgramStatus.PARTIALLY_SCHEDULED,
            bandIds = listOf("band_test"),
            eventIds = listOf(eventBeforeStart.eventId)
        )

        val result = FestivalDataValidator.validate(yearDataWithOnlyStart, listOf(band), listOf(eventBeforeStart))
        assertTrue("Event vor bekanntem startDate muss auch ohne bekanntes endDate abgelehnt werden", result is ValidationResult.Error)
    }

    @Test
    fun testA11_mismatchedCalendarYearInDates_returnsError() {
        val yearDataWrongYearInDate = validYear2026.copy(
            startDate = "2027-07-01",
            endDate = "2027-07-04"
        )

        val result = FestivalDataValidator.validate(yearDataWrongYearInDate, complete2026Bands, complete2026Events)
        assertTrue("Start-/Enddatum mit abweichendem Kalenderjahr muss als Fehler abgelehnt werden", result is ValidationResult.Error)
    }

    // --- Kategorie B: Identitäten und Referenzen ---

    @Test
    fun testB1_duplicateBandIdsInYearData_returnsError() {
        val band = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
        val event = FestivalEvent(
            eventId = "evt_rhz_2026_band_heavysaurus_live_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
            endTime = LocalDateTime.of(2026, 7, 1, 16, 15)
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_heavysaurus", "band_heavysaurus"),
            eventIds = listOf(event.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(event))
        assertTrue("Doppelte Band-IDs in FestivalYearData.bandIds müssen als Fehler erkannt werden", result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue("Fehlermeldung zu doppelten bandIds erwartet", errors.any { it.contains("Doppelte Band-ID") })
    }

    @Test
    fun testB2_duplicateEventIdsInYearData_returnsError() {
        val band = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
        val event = FestivalEvent(
            eventId = "evt_rhz_2026_band_heavysaurus_live_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
            endTime = LocalDateTime.of(2026, 7, 1, 16, 15)
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(event.eventId, event.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(event))
        assertTrue("Doppelte Event-IDs in FestivalYearData.eventIds müssen als Fehler erkannt werden", result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue("Fehlermeldung zu doppelten eventIds erwartet", errors.any { it.contains("Doppelte Event-ID") })
    }

    @Test
    fun testB3_unreferencedBandOrEvent_returnsError() {
        val yearData = validYear2026.copy(
            bandIds = listOf("band_non_existent"),
            eventIds = emptyList()
        )

        val result = FestivalDataValidator.validate(yearData, emptyList(), emptyList())
        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("nicht existierende Band-ID") })
    }

    @Test
    fun testB4_foreignFestivalEvent_returnsError() {
        val band = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
        val foreignEvent = FestivalEvent(
            eventId = "evt_rhz_2027_band_heavysaurus_live_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            stage = "Dark Stage",
            startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
            endTime = LocalDateTime.of(2026, 7, 1, 16, 15)
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(foreignEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(foreignEvent))
        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("gehört zu Festival 'rhz-2027'") })
    }

    @Test
    fun testB5_multipleEventsForSameBand_isAccepted() {
        val band = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
        val concert = FestivalEvent(
            eventId = "evt_rhz_2026_band_heavysaurus_live_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
            endTime = LocalDateTime.of(2026, 7, 1, 16, 15),
            type = EventType.BAND
        )
        val signing = FestivalEvent(
            eventId = "evt_rhz_2026_band_heavysaurus_sig_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Signing Area",
            startTime = LocalDateTime.of(2026, 7, 1, 17, 0),
            endTime = LocalDateTime.of(2026, 7, 1, 17, 30),
            type = EventType.SIGNING
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(concert.eventId, signing.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(concert, signing))
        assertTrue("Mehrere Events derselben Band (Konzert + Autogramm) müssen erlaubt sein", result is ValidationResult.Success)
    }

    @Test
    fun testB6_distinctBandsWithSameName_supportedWithDisambiguation() {
        val band1 = Band(bandId = "band_custom_de", name = "Custom")
        val band2 = Band(bandId = "band_custom_uk", name = "Custom")

        val event1 = FestivalEvent(
            eventId = "evt_rhz_2026_band_custom_de_live_1",
            bandId = "band_custom_de",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
            endTime = LocalDateTime.of(2026, 7, 1, 16, 15)
        )
        val event2 = FestivalEvent(
            eventId = "evt_rhz_2026_band_custom_uk_live_1",
            bandId = "band_custom_uk",
            festivalId = "rhz-2026",
            stage = "Rock Stage",
            startTime = LocalDateTime.of(2026, 7, 1, 16, 20),
            endTime = LocalDateTime.of(2026, 7, 1, 17, 5)
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_custom_de", "band_custom_uk"),
            eventIds = listOf(event1.eventId, event2.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band1, band2), listOf(event1, event2))
        assertTrue("Gleichnamige Bands mit unterschiedlichen IDs müssen unterstützt werden", result is ValidationResult.Success)
    }

    @Test
    fun testB7_globalBandListWithBandsFromOtherYears_isAccepted() {
        val band2026 = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
        val band2027 = Band(bandId = "band_blind_guardian", name = "Blind Guardian")

        val event = FestivalEvent(
            eventId = "evt_rhz_2026_band_heavysaurus_live_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
            endTime = LocalDateTime.of(2026, 7, 1, 16, 15)
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(event.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band2026, band2027), listOf(event))
        assertTrue("Globale Bandliste mit zusätzlichen Künstlern anderer Jahre muss akzeptiert werden", result is ValidationResult.Success)
    }

    @Test
    fun testB8_tamperedEventIdWithWrongBandIdInRegistry_returnsError() {
        val band1 = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
        val band2 = Band(bandId = "band_soulbound", name = "Soulbound")

        val tamperedEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_heavysaurus_live_1",
            bandId = "band_soulbound",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
            endTime = LocalDateTime.of(2026, 7, 1, 16, 15)
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_heavysaurus", "band_soulbound"),
            eventIds = listOf(tamperedEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band1, band2), listOf(tamperedEvent), registry = seedRegistry)
        assertTrue("Manipulierte Event-ID mit falscher Band-ID muss bei Registry-Abgleich abgelehnt werden", result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("Verweist auf Band") || it.contains("CentralIdRegistry") })
    }

    @Test
    fun testB9_legitimateStageOrTimeShift_retainsSameEventId() {
        val band = Band(bandId = "band_heavysaurus", name = "Heavysaurus")

        val shiftedEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_heavysaurus_live_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Rock Stage",
            status = EventStatus.SHIFTED,
            startTime = LocalDateTime.of(2026, 7, 1, 18, 0),
            endTime = LocalDateTime.of(2026, 7, 1, 18, 45)
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(shiftedEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(shiftedEvent), registry = seedRegistry)
        assertTrue("Legitime Bühnen- oder Zeitverschiebung mit unveränderter Event-ID muss valide sein", result is ValidationResult.Success)
    }

    @Test
    fun testB10_strictMode_invalidFestivalId_returnsError() {
        val yearData = validYear2026.copy(festivalId = "rockharz-2026", year = 2026)
        val result = FestivalDataValidator.validate(yearData, complete2026Bands, complete2026Events, strictMode = true, registry = seedRegistry)

        assertTrue("Im strictMode muss festivalId exakt 'rhz-2026' entsprechen", result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("strictMode") })
    }

    @Test
    fun testB11_strictMode_unassignedEvents_returnsError() {
        val band = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
        val event = FestivalEvent(
            eventId = "evt_rhz_2026_band_heavysaurus_live_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
            endTime = LocalDateTime.of(2026, 7, 1, 16, 15)
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_heavysaurus"),
            eventIds = emptyList()
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(event), strictMode = true, registry = seedRegistry)
        assertTrue("Im strictMode muss geladenes Event, das nicht in eventIds steht, als Fehler abgelehnt werden", result is ValidationResult.Error)
    }

    @Test
    fun testB12_strictMode_unregisteredEventInRegistry_returnsError() {
        val band = Band(bandId = "band_new", name = "New Unregistered Band")
        val unregisteredEvent = FestivalEvent(
            eventId = "evt_rhz_2026_unregistered_live_1",
            bandId = "band_new",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
            endTime = LocalDateTime.of(2026, 7, 1, 16, 15)
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_new"),
            eventIds = listOf(unregisteredEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(unregisteredEvent), strictMode = true, registry = seedRegistry)
        assertTrue("Im strictMode muss ein nicht im Registry registriertes Event abgelehnt werden", result is ValidationResult.Error)
    }

    @Test
    fun testB13_strictMode_emptyBandIdsInYearData_returnsError() {
        val band = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
        val event = FestivalEvent(
            eventId = "evt_rhz_2026_band_heavysaurus_live_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
            endTime = LocalDateTime.of(2026, 7, 1, 16, 15)
        )

        val yearDataEmptyBands = validYear2026.copy(
            bandIds = emptyList(),
            eventIds = listOf(event.eventId)
        )

        val result = FestivalDataValidator.validate(yearDataEmptyBands, listOf(band), listOf(event), strictMode = true, registry = seedRegistry)
        assertTrue("Im strictMode darf yearData.bandIds nicht leer sein, wenn Bands vorhanden sind", result is ValidationResult.Error)
    }

    @Test
    fun testB14_strictMode_missingRegistry_returnsError() {
        val result = FestivalDataValidator.validate(validYear2026, complete2026Bands, complete2026Events, strictMode = true, registry = null)
        assertTrue("Im strictMode muss ein fehlendes Registry abgelehnt werden", result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("CentralIdRegistry") })
    }

    // --- Kategorie C: Unvollständige Festivalankündigungen ---

    @Test
    fun testC1_announcedBandWithoutEvents_isAcceptedInAnnouncedStatus() {
        val band = Band(bandId = "band_announced_only", name = "Announced Band")
        val yearData = validYear2026.copy(
            programStatus = ProgramStatus.ANNOUNCED,
            bandIds = listOf("band_announced_only"),
            eventIds = emptyList()
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), emptyList())
        assertTrue("Angekündigte Band ohne Events im ANNOUNCED-Status darf keinen Fehler auslösen", result is ValidationResult.Success)
    }

    @Test
    fun testC2_eventWithoutTime_isAcceptedWithWarningInAnnouncedStatus() {
        val band = Band(bandId = "band_partially_scheduled", name = "Partial Band")
        val unscheduledEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_partially_scheduled_live_1",
            bandId = "band_partially_scheduled",
            festivalId = "rhz-2026",
            status = EventStatus.ANNOUNCED,
            startTime = null,
            endTime = null
        )

        val yearData = validYear2026.copy(
            programStatus = ProgramStatus.PARTIALLY_SCHEDULED,
            bandIds = listOf("band_partially_scheduled"),
            eventIds = listOf(unscheduledEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(unscheduledEvent))
        assertTrue("Event ohne Uhrzeit im PARTIALLY_SCHEDULED Status muss als valide akzeptiert werden", result is ValidationResult.Success)
    }

    @Test
    fun testC3_archivedYear_isAccepted() {
        val yearData = validYear2026.copy(
            programStatus = ProgramStatus.ARCHIVED,
            bandIds = complete2026Bands.map { it.bandId },
            eventIds = complete2026Events.map { it.eventId }
        )
        val result = FestivalDataValidator.validate(yearData, complete2026Bands, complete2026Events)
        assertTrue("Archiviertes Festivaljahr mit echtem Datenbestand muss als valide akzeptiert werden", result is ValidationResult.Success)
    }

    @Test
    fun testC4_missingRequiredInfoInFullRunningOrder_returnsError() {
        val band = Band(bandId = "band_incomplete", name = "Incomplete Band")
        val incompleteEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_incomplete_live_1",
            bandId = "band_incomplete",
            festivalId = "rhz-2026",
            status = EventStatus.SCHEDULED,
            startTime = null,
            endTime = null,
            stage = null
        )

        val yearData = validYear2026.copy(
            programStatus = ProgramStatus.FULL_RUNNING_ORDER,
            bandIds = listOf("band_incomplete"),
            eventIds = listOf(incompleteEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(incompleteEvent), strictMode = true, registry = seedRegistry)
        assertTrue("Fehlende Uhrzeit/Bühne bei FULL_RUNNING_ORDER im strictMode muss als Fehler abgelehnt werden", result is ValidationResult.Error)
    }

    @Test
    fun testC5_fullRunningOrder_cancelledEventMissingTimes_isAccepted() {
        val band = Band(bandId = "band_cancelled", name = "Cancelled Band")
        val cancelledEventWithoutTimes = FestivalEvent(
            eventId = "evt_rhz_2026_band_cancelled_live_1",
            bandId = "band_cancelled",
            festivalId = "rhz-2026",
            status = EventStatus.CANCELLED,
            startTime = null,
            endTime = null,
            stage = null
        )

        val yearData = validYear2026.copy(
            programStatus = ProgramStatus.FULL_RUNNING_ORDER,
            bandIds = listOf("band_cancelled"),
            eventIds = listOf(cancelledEventWithoutTimes.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(cancelledEventWithoutTimes))
        assertTrue("Abgesagtes Event ohne Uhrzeiten darf bei FULL_RUNNING_ORDER zugelassen werden", result is ValidationResult.Success)
    }

    // --- Kategorie D: Zeitangaben ---

    @Test
    fun testD1_endTimeBeforeStartTime_returnsError() {
        val band = Band(bandId = "band_invalid_times", name = "Invalid Times Band")
        val invalidEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_invalid_times_live_1",
            bandId = "band_invalid_times",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            startTime = LocalDateTime.of(2026, 7, 2, 18, 0),
            endTime = LocalDateTime.of(2026, 7, 2, 17, 0)
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_invalid_times"),
            eventIds = listOf(invalidEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(invalidEvent))
        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("Endzeit") && it.contains("nach der Startzeit") })
    }

    @Test
    fun testD2_mismatchedDayDateAndStartTime_returnsError() {
        val band = Band(bandId = "band_mismatched_day", name = "Mismatched Day Band")
        val mismatchedEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_mismatched_day_live_1",
            bandId = "band_mismatched_day",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            dayDate = "2026-07-01",
            startTime = LocalDateTime.of(2026, 7, 3, 15, 0),
            endTime = LocalDateTime.of(2026, 7, 3, 16, 0)
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_mismatched_day"),
            eventIds = listOf(mismatchedEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(mismatchedEvent))
        assertTrue("Widerspruch zwischen dayDate und startTime muss als Fehler erkannt werden", result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue("Fehler bezüglich dayDate Mismatch erwartet", errors.any { it.contains("dayDate") || it.contains("Widerspruch") })
    }

    @Test
    fun testD3_postMidnightStartTimeWithPreviousDayDate_isAccepted() {
        val band = Band(bandId = "band_steve_n_seagulls", name = "Steve 'N' Seagulls")
        val postMidnightEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_steve_n_seagulls_live_1",
            bandId = "band_steve_n_seagulls",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            dayDate = "2026-07-01",
            startTime = LocalDateTime.of(2026, 7, 2, 0, 10),
            endTime = LocalDateTime.of(2026, 7, 2, 1, 10)
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_steve_n_seagulls"),
            eventIds = listOf(postMidnightEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(postMidnightEvent))
        assertTrue("Auftritt nach Mitternacht mit dem dayDate der Festivalnacht muss akzeptiert werden", result is ValidationResult.Success)
    }

    @Test
    fun testD4_parallelEventsAndSigningSessions_areAccepted() {
        val band1 = Band(bandId = "band_heavysaurus", name = "Heavysaurus")

        val concert1 = FestivalEvent(
            eventId = "evt_rhz_2026_band_heavysaurus_live_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
            endTime = LocalDateTime.of(2026, 7, 1, 16, 15)
        )

        val signing1 = FestivalEvent(
            eventId = "evt_rhz_2026_band_heavysaurus_sig_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Signing Area",
            type = EventType.SIGNING,
            startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
            endTime = LocalDateTime.of(2026, 7, 1, 16, 0)
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(concert1.eventId, signing1.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band1), listOf(concert1, signing1))
        assertTrue("Parallele Veranstaltungen auf unterschiedlichen Bühnen/Bereichen müssen erlaubt sein", result is ValidationResult.Success)
    }

    // --- Kategorie E: Absagen und Ersatzveranstaltungen ---

    @Test
    fun testE1_selfReferencingReplacement_returnsError() {
        val selfEvent = FestivalEvent(
            eventId = "evt_self",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            status = EventStatus.CANCELLED,
            replacedEventId = "evt_self"
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(selfEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(Band(bandId = "band_heavysaurus", name = "Heavysaurus")), listOf(selfEvent))
        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("referenziert sich selbst") })
    }

    @Test
    fun testE2_missingReplacementEvent_returnsError() {
        val cancelledEvent = FestivalEvent(
            eventId = "evt_cancelled",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            status = EventStatus.CANCELLED,
            replacedEventId = "evt_non_existent_replacement"
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(cancelledEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(Band(bandId = "band_heavysaurus", name = "Heavysaurus")), listOf(cancelledEvent))
        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("nicht existierendes Ersatz-Event") })
    }

    @Test
    fun testE3_crossFestivalReplacement_returnsError() {
        val cancelledEvent = FestivalEvent(
            eventId = "evt_rhz_2026_cancelled",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            status = EventStatus.CANCELLED,
            replacedEventId = "evt_rhz_2027_replacement"
        )

        val foreignReplacementEvent = FestivalEvent(
            eventId = "evt_rhz_2027_replacement",
            bandId = "band_soulbound",
            festivalId = "rhz-2027",
            stage = "Rock Stage",
            status = EventStatus.SCHEDULED
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(cancelledEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(Band(bandId = "band_heavysaurus", name = "Heavysaurus")), listOf(cancelledEvent, foreignReplacementEvent))
        assertTrue("Festivalübergreifendes Ersatz-Event muss abgelehnt werden", result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("Festivalübergreifend") || it.contains("rhz-2027") })
    }

    @Test
    fun testE4_cyclicReplacementGraph_returnsError() {
        val eventA = FestivalEvent(
            eventId = "evt_A",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            status = EventStatus.CANCELLED,
            replacedEventId = "evt_B"
        )
        val eventB = FestivalEvent(
            eventId = "evt_B",
            bandId = "band_soulbound",
            festivalId = "rhz-2026",
            stage = "Rock Stage",
            status = EventStatus.CANCELLED,
            replacedEventId = "evt_A"
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_heavysaurus", "band_soulbound"),
            eventIds = listOf(eventA.eventId, eventB.eventId)
        )

        val bands = listOf(Band(bandId = "band_heavysaurus", name = "Heavysaurus"), Band(bandId = "band_soulbound", name = "Soulbound"))
        val result = FestivalDataValidator.validate(yearData, bands, listOf(eventA, eventB))
        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("Zyklische Ersatz-Event-Verknüpfung") })
    }

    @Test
    fun testE5_scheduledEventWithReplacement_returnsError() {
        val scheduledEventWithReplacement = FestivalEvent(
            eventId = "evt_rhz_2026_scheduled",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            status = EventStatus.SCHEDULED,
            startTime = LocalDateTime.of(2026, 7, 2, 18, 0),
            endTime = LocalDateTime.of(2026, 7, 2, 19, 0),
            replacedEventId = "evt_rhz_2026_target"
        )

        val targetEvent = FestivalEvent(
            eventId = "evt_rhz_2026_target",
            bandId = "band_soulbound",
            festivalId = "rhz-2026",
            stage = "Rock Stage",
            status = EventStatus.CANCELLED,
            startTime = LocalDateTime.of(2026, 7, 2, 19, 15),
            endTime = LocalDateTime.of(2026, 7, 2, 20, 0)
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_heavysaurus", "band_soulbound"),
            eventIds = listOf(scheduledEventWithReplacement.eventId, targetEvent.eventId)
        )

        val bands = listOf(Band(bandId = "band_heavysaurus", name = "Heavysaurus"), Band(bandId = "band_soulbound", name = "Soulbound"))

        val strictResult = FestivalDataValidator.validate(yearData, bands, listOf(scheduledEventWithReplacement, targetEvent), strictMode = true, registry = seedRegistry)
        assertTrue("SCHEDULED Status mit replacedEventId muss im strictMode als unzulässig abgelehnt werden", strictResult is ValidationResult.Error)
        val errors = (strictResult as ValidationResult.Error).errors
        assertTrue("Fehlermeldung zu replacedEventId nur bei CANCELLED erwartet", errors.any { it.contains("replacedEventId darf im strictMode nur") })

        val compatResult = FestivalDataValidator.validate(yearData, bands, listOf(scheduledEventWithReplacement, targetEvent), strictMode = false)
        assertTrue("Im Kompatibilitätsmodus darf die Umkehrreferenz akzeptiert werden", compatResult is ValidationResult.Success)
    }

    @Test
    fun testE5b_shiftedEventWithReplacement_returnsError() {
        val shiftedEventWithReplacement = FestivalEvent(
            eventId = "evt_rhz_2026_shifted",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            status = EventStatus.SHIFTED,
            startTime = LocalDateTime.of(2026, 7, 2, 18, 0),
            endTime = LocalDateTime.of(2026, 7, 2, 19, 0),
            replacedEventId = "evt_rhz_2026_target"
        )

        val targetEvent = FestivalEvent(
            eventId = "evt_rhz_2026_target",
            bandId = "band_soulbound",
            festivalId = "rhz-2026",
            stage = "Rock Stage",
            status = EventStatus.SCHEDULED,
            startTime = LocalDateTime.of(2026, 7, 2, 19, 15),
            endTime = LocalDateTime.of(2026, 7, 2, 20, 0)
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_heavysaurus", "band_soulbound"),
            eventIds = listOf(shiftedEventWithReplacement.eventId, targetEvent.eventId)
        )

        val bands = listOf(Band(bandId = "band_heavysaurus", name = "Heavysaurus"), Band(bandId = "band_soulbound", name = "Soulbound"))
        val result = FestivalDataValidator.validate(yearData, bands, listOf(shiftedEventWithReplacement, targetEvent), strictMode = true, registry = seedRegistry)
        assertTrue("SHIFTED Status mit replacedEventId muss im strictMode abgelehnt werden", result is ValidationResult.Error)
    }

    @Test
    fun testE5c_announcedEventWithReplacement_returnsError() {
        val announcedEventWithReplacement = FestivalEvent(
            eventId = "evt_rhz_2026_announced",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            status = EventStatus.ANNOUNCED,
            replacedEventId = "evt_rhz_2026_target"
        )

        val targetEvent = FestivalEvent(
            eventId = "evt_rhz_2026_target",
            bandId = "band_soulbound",
            festivalId = "rhz-2026",
            status = EventStatus.SCHEDULED,
            stage = "Rock Stage",
            startTime = LocalDateTime.of(2026, 7, 2, 19, 15),
            endTime = LocalDateTime.of(2026, 7, 2, 20, 0)
        )

        val yearData = validYear2026.copy(
            programStatus = ProgramStatus.PARTIALLY_SCHEDULED,
            bandIds = listOf("band_heavysaurus", "band_soulbound"),
            eventIds = listOf(announcedEventWithReplacement.eventId, targetEvent.eventId)
        )

        val bands = listOf(Band(bandId = "band_heavysaurus", name = "Heavysaurus"), Band(bandId = "band_soulbound", name = "Soulbound"))
        val result = FestivalDataValidator.validate(yearData, bands, listOf(announcedEventWithReplacement, targetEvent), strictMode = true, registry = seedRegistry)
        assertTrue("ANNOUNCED Status mit replacedEventId muss im strictMode abgelehnt werden", result is ValidationResult.Error)
    }

    @Test
    fun testE6_validReplacementEvent_isAccepted() {
        val cancelledEvent = FestivalEvent(
            eventId = "evt_rhz_2026_cancelled",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            status = EventStatus.CANCELLED,
            replacedEventId = "evt_rhz_2026_replacement"
        )

        val replacementEvent = FestivalEvent(
            eventId = "evt_rhz_2026_replacement",
            bandId = "band_soulbound",
            festivalId = "rhz-2026",
            stage = "Rock Stage",
            status = EventStatus.SCHEDULED,
            startTime = LocalDateTime.of(2026, 7, 2, 18, 0),
            endTime = LocalDateTime.of(2026, 7, 2, 19, 0)
        )

        val yearData = validYear2026.copy(
            bandIds = listOf("band_heavysaurus", "band_soulbound"),
            eventIds = listOf(cancelledEvent.eventId, replacementEvent.eventId)
        )

        val bands = listOf(Band(bandId = "band_heavysaurus", name = "Heavysaurus"), Band(bandId = "band_soulbound", name = "Soulbound"))
        val result = FestivalDataValidator.validate(yearData, bands, listOf(cancelledEvent, replacementEvent))
        assertTrue("Gültige Ersatzveranstaltung muss akzeptiert werden: $result", result is ValidationResult.Success)
    }

    // --- Kategorie F: Alarmberechtigung ---

    @Test
    fun testF1_cancelledEvent_isNotAlarmEligibleAndNotSchedulable() {
        val cancelledEvent = FestivalEvent(
            eventId = "evt_cancelled",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            status = EventStatus.CANCELLED,
            startTime = LocalDateTime.of(2027, 7, 7, 16, 0),
            endTime = LocalDateTime.of(2027, 7, 7, 17, 0)
        )

        assertFalse("Abgesagte Events dürfen nicht alarmfähig sein", cancelledEvent.isAlarmEligible)

        val clockBefore = Clock.fixed(Instant.parse("2027-07-01T10:00:00Z"), FESTIVAL_ZONE)
        assertFalse("Abgesagte Events dürfen keine Alarme einplanen", cancelledEvent.isAlarmSchedulableNow(15, clockBefore, false))
    }

    @Test
    fun testF2_eventWithoutStartTime_isNotAlarmEligible() {
        val unscheduledEvent = FestivalEvent(
            eventId = "evt_unscheduled",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            status = EventStatus.ANNOUNCED,
            startTime = null,
            endTime = null
        )

        assertFalse("Events ohne Startzeit sind nicht alarmfähig", unscheduledEvent.isAlarmEligible)
        assertFalse("Events ohne Startzeit können nicht eingeplant werden", unscheduledEvent.isAlarmSchedulableNow(15, Clock.system(FESTIVAL_ZONE), false))
    }

    @Test
    fun testF3_pastEvent_isNotSchedulableNow() {
        val pastEvent = FestivalEvent(
            eventId = "evt_past",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            status = EventStatus.SCHEDULED,
            startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
            endTime = LocalDateTime.of(2026, 7, 1, 16, 15)
        )

        assertTrue(pastEvent.isAlarmEligible)

        val clockAfter = Clock.fixed(Instant.parse("2026-07-02T10:00:00Z"), FESTIVAL_ZONE)
        assertFalse("Vergangene Events dürfen keinen neuen Alarm einplanen", pastEvent.isAlarmSchedulableNow(15, clockAfter, false))
    }

    @Test
    fun testF4_archivedYearEvent_isNotSchedulableNow() {
        val futureEventInArchivedYear = FestivalEvent(
            eventId = "evt_archived_future",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            status = EventStatus.SCHEDULED,
            startTime = LocalDateTime.of(2027, 7, 7, 16, 0),
            endTime = LocalDateTime.of(2027, 7, 7, 17, 0)
        )

        val clockBefore = Clock.fixed(Instant.parse("2027-07-01T10:00:00Z"), FESTIVAL_ZONE)
        assertFalse("Events in archivierten Festivaljahren dürfen keinen Alarm einplanen", futureEventInArchivedYear.isAlarmSchedulableNow(15, clockBefore, isArchivedYear = true))
    }

    @Test
    fun testF5_futureEvent_isSchedulableNow() {
        val futureEvent = FestivalEvent(
            eventId = "evt_future",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            status = EventStatus.SCHEDULED,
            startTime = LocalDateTime.of(2027, 7, 7, 16, 0),
            endTime = LocalDateTime.of(2027, 7, 7, 17, 0)
        )

        val clockBefore = Clock.fixed(Instant.parse("2027-07-01T10:00:00Z"), FESTIVAL_ZONE)
        assertTrue("Künftige valide Events müssen alarmfähig und einplanbar sein", futureEvent.isAlarmSchedulableNow(15, clockBefore, isArchivedYear = false))
    }

    @Test
    fun testF6_invalidReminderInterval_isNotSchedulableContextually() {
        val futureEvent = FestivalEvent(
            eventId = "evt_future",
            bandId = "band_heavysaurus_2027",
            festivalId = "rhz-2027",
            status = EventStatus.SCHEDULED,
            startTime = LocalDateTime.of(2027, 7, 7, 16, 0),
            endTime = LocalDateTime.of(2027, 7, 7, 17, 0)
        )

        val clockBefore = Clock.fixed(Instant.parse("2027-07-01T10:00:00Z"), FESTIVAL_ZONE)
        val yearData2027 = FestivalYearData(
            festivalId = "rhz-2027",
            year = 2027,
            name = "ROCKHARZ 2027",
            startDate = "2027-07-07",
            endDate = "2027-07-10",
            timeZone = "Europe/Berlin",
            programStatus = ProgramStatus.PARTIALLY_SCHEDULED,
            bandIds = listOf("band_heavysaurus_2027"),
            eventIds = listOf(futureEvent.eventId)
        )

        assertFalse("Ungültiges Intervall (45 Min) muss abgelehnt werden", FestivalDataValidator.isEventAlarmSchedulableContextually(futureEvent, yearData2027, 45, clockBefore))
        assertTrue("Gültiges Intervall (15 Min) muss akzeptiert werden", FestivalDataValidator.isEventAlarmSchedulableContextually(futureEvent, yearData2027, 15, clockBefore))
    }

    @Test
    fun testF7_differentTimeZones_alarmEligibilityDiffers() {
        val eventTime = LocalDateTime.of(2027, 7, 7, 16, 0)
        val eventBerlin = FestivalEvent(
            eventId = "evt_rhz_2027_test",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            status = EventStatus.SCHEDULED,
            startTime = eventTime,
            endTime = eventTime.plusHours(1)
        )

        val yearDataBerlin = FestivalYearData(
            festivalId = "rhz-2027",
            year = 2027,
            name = "ROCKHARZ 2027",
            startDate = "2027-07-07",
            endDate = "2027-07-10",
            timeZone = "Europe/Berlin",
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(eventBerlin.eventId)
        )

        val yearDataNY = yearDataBerlin.copy(timeZone = "America/New_York")

        val clockFixed = Clock.fixed(Instant.parse("2027-07-07T14:10:00Z"), ZoneId.of("UTC"))

        assertFalse("In Berlin (UTC+2) ist der Alarm bereits vergangen",
            FestivalDataValidator.isEventAlarmSchedulableContextually(eventBerlin, yearDataBerlin, 15, clockFixed)
        )

        assertTrue("In New York (UTC-4) liegt der Alarm noch in der Zukunft",
            FestivalDataValidator.isEventAlarmSchedulableContextually(eventBerlin, yearDataNY, 15, clockFixed)
        )
    }

    @Test
    fun testF8_dstTransitionGapsAndAmbiguities() {
        val gapEvent = FestivalEvent(
            eventId = "evt_dst_gap",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            status = EventStatus.SCHEDULED,
            startTime = LocalDateTime.of(2027, 3, 28, 2, 30),
            endTime = LocalDateTime.of(2027, 3, 28, 3, 30)
        )

        val yearData = FestivalYearData(
            festivalId = "rhz-2027",
            year = 2027,
            name = "ROCKHARZ 2027",
            startDate = "2027-03-25",
            endDate = "2027-03-30",
            timeZone = "Europe/Berlin",
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(gapEvent.eventId)
        )

        val clockFixed = Clock.fixed(Instant.parse("2027-03-01T10:00:00Z"), ZoneId.of("UTC"))

        assertFalse("Ungültige Uhrzeit während der Zeitumstellung darf keinen Alarm auslösen",
            FestivalDataValidator.isEventAlarmSchedulableContextually(gapEvent, yearData, 15, clockFixed)
        )
    }

    @Test
    fun testF9_eventOutsideFestivalRange_alarmRejected() {
        val outsideEvent = FestivalEvent(
            eventId = "evt_outside_alarm",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            status = EventStatus.SCHEDULED,
            startTime = LocalDateTime.of(2026, 8, 15, 15, 0),
            endTime = LocalDateTime.of(2026, 8, 15, 16, 0)
        )

        val clockBefore = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneId.of("UTC"))

        assertFalse("Alarm für Event außerhalb des Festivalzeitraums muss abgelehnt werden",
            FestivalDataValidator.isEventAlarmSchedulableContextually(outsideEvent, validYear2026, 15, clockBefore)
        )
    }

    // --- Kategorie G: Referenzen auf Jahresdesigns ---

    @Test
    fun testG1_nonExistentThemePresetId_returnsError() {
        val yearData = validYear2026.copy(
            themePresetId = "non_existent_theme_id",
            bandIds = complete2026Bands.map { it.bandId },
            eventIds = complete2026Events.map { it.eventId }
        )
        val result = FestivalDataValidator.validate(yearData, complete2026Bands, complete2026Events, listOf(sampleThemePreset))

        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("themePresetId") && it.contains("existiert nicht") })
    }

    @Test
    fun testG2_validThemePresetId_passesValidation() {
        val yearData = validYear2026.copy(
            themePresetId = "theme_rockharz_2026",
            bandIds = complete2026Bands.map { it.bandId },
            eventIds = complete2026Events.map { it.eventId }
        )
        val result = FestivalDataValidator.validate(yearData, complete2026Bands, complete2026Events, listOf(sampleThemePreset))

        assertTrue(result is ValidationResult.Success)
    }

    @Test
    fun testG3_duplicateThemeIdInPresets_returnsError() {
        val duplicatePresets = listOf(sampleThemePreset, sampleThemePreset)
        val result = FestivalDataValidator.validate(validYear2026, complete2026Bands, complete2026Events, duplicatePresets)

        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("Doppelte Theme-ID") })
    }

    @Test
    fun testG4_themePresetsOtherYearsInGlobalList_isAccepted() {
        val theme2025 = sampleThemePreset.copy(themeId = "theme_2025", festivalYearRef = 2025)
        val theme2026 = sampleThemePreset.copy(themeId = "theme_2026", festivalYearRef = 2026)
        val theme2027 = sampleThemePreset.copy(themeId = "theme_2027", festivalYearRef = 2027)

        val globalThemes = listOf(theme2025, theme2026, theme2027)
        val yearData = validYear2026.copy(
            themePresetId = "theme_2026",
            bandIds = complete2026Bands.map { it.bandId },
            eventIds = complete2026Events.map { it.eventId }
        )

        val result = FestivalDataValidator.validate(yearData, complete2026Bands, complete2026Events, globalThemes, strictMode = true, registry = seedRegistry)
        assertTrue("Globale Theme-Liste mit Themes anderer Jahre muss im strictMode akzeptiert werden, solange das gewählte Theme zum Jahr passt", result is ValidationResult.Success)
    }
}

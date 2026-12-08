package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.Band
import com.rhz2026bandplaner.data.CentralIdRegistry
import com.rhz2026bandplaner.data.EventStatus
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalDataValidator
import com.rhz2026bandplaner.data.FestivalEvent
import com.rhz2026bandplaner.data.FestivalYearData
import com.rhz2026bandplaner.data.Legacy2026IdentitySeed
import com.rhz2026bandplaner.data.ProgramStatus
import com.rhz2026bandplaner.data.ValidationResult
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class FestivalDataValidatorImportSafetyTest {

    private val registry: CentralIdRegistry by lazy {
        Legacy2026IdentitySeed.createCentralIdRegistry()
    }

    private val baseYearData2026 = FestivalYearData(
        festivalId = "rhz-2026",
        year = 2026,
        name = "ROCKHARZ 2026",
        startDate = "2026-07-01",
        endDate = "2026-07-04",
        programStatus = ProgramStatus.PARTIALLY_SCHEDULED,
        bandIds = listOf("band_heavysaurus", "band_soulbound"),
        eventIds = listOf("evt_rhz_2026_band_heavysaurus_live_1")
    )

    private val sampleBand = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
    private val sampleEvent = FestivalEvent(
        eventId = "evt_rhz_2026_band_heavysaurus_live_1",
        bandId = "band_heavysaurus",
        festivalId = "rhz-2026",
        dayDate = "2026-07-01",
        startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
        endTime = LocalDateTime.of(2026, 7, 1, 16, 15),
        stage = "Dark Stage",
        status = EventStatus.SCHEDULED
    )

    @Test
    fun testAnnouncedWithoutTimes_isAcceptedInStrictMode_whenProgramStatusIsAnnounced() {
        val band = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
        val announcedEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_heavysaurus_live_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            status = EventStatus.ANNOUNCED,
            startTime = null,
            endTime = null,
            stage = null
        )

        val yearData = baseYearData2026.copy(
            programStatus = ProgramStatus.ANNOUNCED,
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(announcedEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(announcedEvent), strictMode = true, registry = registry)
        assertTrue("Incomplete ANNOUNCED event in strictMode must be accepted when programStatus is ANNOUNCED: $result", result is ValidationResult.Success)
    }

    @Test
    fun testPartiallyScheduledWithIncompleteEvents_isAcceptedInStrictMode() {
        val band = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
        val incompleteEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_heavysaurus_live_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            status = EventStatus.ANNOUNCED,
            dayDate = "2026-07-01",
            startTime = null,
            endTime = null,
            stage = null
        )

        val yearData = baseYearData2026.copy(
            programStatus = ProgramStatus.PARTIALLY_SCHEDULED,
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(incompleteEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(incompleteEvent), strictMode = true, registry = registry)
        assertTrue("Incomplete events in PARTIALLY_SCHEDULED status must be accepted in strictMode: $result", result is ValidationResult.Success)
    }

    @Test
    fun testFullRunningOrderIncompleteEvent_isRejectedInStrictMode() {
        val band = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
        val incompleteEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_heavysaurus_live_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            status = EventStatus.SCHEDULED,
            startTime = null,
            endTime = null,
            stage = null
        )

        val yearData = baseYearData2026.copy(
            programStatus = ProgramStatus.FULL_RUNNING_ORDER,
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(incompleteEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(incompleteEvent), strictMode = true, registry = registry)
        assertTrue("Incomplete active event in FULL_RUNNING_ORDER must be rejected in strictMode", result is ValidationResult.Error)
    }

    @Test
    fun testCancelledEventMissingTimes_isAcceptedInFullRunningOrder() {
        val band = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
        val cancelledEventWithoutTimes = FestivalEvent(
            eventId = "evt_rhz_2026_band_heavysaurus_live_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            status = EventStatus.CANCELLED,
            startTime = null,
            endTime = null,
            stage = null
        )

        val yearData = baseYearData2026.copy(
            programStatus = ProgramStatus.FULL_RUNNING_ORDER,
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(cancelledEventWithoutTimes.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(cancelledEventWithoutTimes), strictMode = true, registry = registry)
        assertTrue("CANCELLED event missing times/stage in FULL_RUNNING_ORDER must be accepted: $result", result is ValidationResult.Success)
    }

    @Test
    fun testEdgeTimeExact0600BoundaryEnd_isAccepted() {
        val band = Band(bandId = "band_soen", name = "Soen")
        val exactBoundaryEndEvent = FestivalEvent(
            eventId = "evt_rhz_2026_soen_edge_1",
            bandId = "band_soen",
            festivalId = "rhz-2026",
            dayDate = "2026-07-04",
            startTime = LocalDateTime.of(2026, 7, 5, 5, 0),
            endTime = LocalDateTime.of(2026, 7, 5, 6, 0),
            stage = "Dark Stage",
            status = EventStatus.SCHEDULED
        )

        val yearData = baseYearData2026.copy(
            bandIds = listOf("band_soen"),
            eventIds = listOf(exactBoundaryEndEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(exactBoundaryEndEvent), strictMode = false)
        assertTrue("Event ending at exactly 06:00 on day after endDate must be accepted: $result", result is ValidationResult.Success)
    }

    @Test
    fun testExact0600BoundaryStart_isRejected() {
        val band = Band(bandId = "band_soen", name = "Soen")
        val boundaryStartEvent = FestivalEvent(
            eventId = "evt_rhz_2026_soen_edge_2",
            bandId = "band_soen",
            festivalId = "rhz-2026",
            dayDate = "2026-07-04",
            startTime = LocalDateTime.of(2026, 7, 5, 6, 0),
            endTime = LocalDateTime.of(2026, 7, 5, 7, 0),
            stage = "Dark Stage",
            status = EventStatus.SCHEDULED
        )

        val yearData = baseYearData2026.copy(
            bandIds = listOf("band_soen"),
            eventIds = listOf(boundaryStartEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(boundaryStartEvent), strictMode = false)
        assertTrue("Event starting at or after 06:00 on day after endDate must be rejected", result is ValidationResult.Error)
    }

    @Test
    fun testFirstFestivalDay0559_isRejected() {
        val band = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
        val earlyEvent = FestivalEvent(
            eventId = "evt_rhz_2026_early_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            dayDate = "2026-07-01",
            startTime = LocalDateTime.of(2026, 7, 1, 5, 59),
            endTime = LocalDateTime.of(2026, 7, 1, 6, 30),
            stage = "Dark Stage",
            status = EventStatus.SCHEDULED
        )

        val yearData = baseYearData2026.copy(
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(earlyEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(earlyEvent))
        assertTrue("Start time at 05:59 on first festival day (before 06:00 AM start) must be rejected", result is ValidationResult.Error)
    }

    @Test
    fun testFirstFestivalDay0600_isAccepted() {
        val band = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
        val exactStartEvent = FestivalEvent(
            eventId = "evt_rhz_2026_exact_start_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            dayDate = "2026-07-01",
            startTime = LocalDateTime.of(2026, 7, 1, 6, 0),
            endTime = LocalDateTime.of(2026, 7, 1, 7, 0),
            stage = "Dark Stage",
            status = EventStatus.SCHEDULED
        )

        val yearData = baseYearData2026.copy(
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(exactStartEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band), listOf(exactStartEvent))
        assertTrue("Start time at exactly 06:00 on first festival day must be accepted: $result", result is ValidationResult.Success)
    }

    @Test
    fun testWrongDayDateWithUnknownBoundaries_isRejected() {
        val band = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
        val mismatchedDayEvent = FestivalEvent(
            eventId = "evt_rhz_2026_mismatch_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            dayDate = "2026-07-02",
            startTime = LocalDateTime.of(2026, 7, 1, 15, 0),
            endTime = LocalDateTime.of(2026, 7, 1, 16, 0),
            stage = "Dark Stage",
            status = EventStatus.SCHEDULED
        )

        val yearDataUnknownBoundaries = baseYearData2026.copy(
            startDate = null,
            endDate = null,
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(mismatchedDayEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearDataUnknownBoundaries, listOf(band), listOf(mismatchedDayEvent))
        assertTrue("Mismatching dayDate must be rejected even when startDate and endDate are unknown", result is ValidationResult.Error)
    }

    @Test
    fun testInvalidFestivalIdInAlarmCheck_returnsFalse() {
        val event = sampleEvent.copy(festivalId = "rockharz-2026")
        val clockFixed = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneId.of("UTC"))

        assertFalse("Invalid festivalId in alarm check must return false",
            FestivalDataValidator.isEventAlarmSchedulableContextually(event, baseYearData2026, 15, clockFixed)
        )
    }

    @Test
    fun testInvalidFestivalIdSameInBoth_returnsFalse() {
        val invalidYearData = baseYearData2026.copy(festivalId = "rockharz-2026")
        val invalidEvent = sampleEvent.copy(festivalId = "rockharz-2026")
        val clockFixed = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneId.of("UTC"))

        assertFalse("When festivalId does not follow 'rhz-YYYY' format in both yearData and event, alarm check must return false",
            FestivalDataValidator.isEventAlarmSchedulableContextually(invalidEvent, invalidYearData, 15, clockFixed)
        )
    }

    @Test
    fun testMissingFestivalBoundariesInAlarmCheck_returnsFalse() {
        val yearDataNoBoundaries = baseYearData2026.copy(startDate = null, endDate = null)
        val clockFixed = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneId.of("UTC"))

        assertFalse("Alarm check must return false when festival boundaries are missing/null in yearData",
            FestivalDataValidator.isEventAlarmSchedulableContextually(sampleEvent, yearDataNoBoundaries, 15, clockFixed)
        )
    }

    @Test
    fun testExplicitlyEmptyEventListVsNullInAlarmCheck() {
        val clockFixed = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneId.of("UTC"))

        assertFalse("Explicitly empty events list must cause alarm check to return false",
            FestivalDataValidator.isEventAlarmSchedulableContextually(sampleEvent, baseYearData2026, 15, clockFixed, listOf(sampleBand), emptyList())
        )

        assertTrue("Null events list (unpassed) must allow alarm check to succeed",
            FestivalDataValidator.isEventAlarmSchedulableContextually(sampleEvent, baseYearData2026, 15, clockFixed, listOf(sampleBand), null)
        )
    }

    @Test
    fun testDuplicateEventIdsInPassedEventsList_returnsFalse() {
        val clockFixed = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneId.of("UTC"))
        val duplicateList = listOf(sampleEvent, sampleEvent)

        assertFalse("Duplicate event IDs in passed events list must cause alarm check to return false",
            FestivalDataValidator.isEventAlarmSchedulableContextually(sampleEvent, baseYearData2026, 15, clockFixed, listOf(sampleBand), duplicateList)
        )
    }

    @Test
    fun testDuplicateBandIdsInPassedBandsList_returnsFalse() {
        val clockFixed = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneId.of("UTC"))
        val duplicateBands = listOf(sampleBand, sampleBand)

        assertFalse("Duplicate band IDs in passed bands list must cause alarm check to return false",
            FestivalDataValidator.isEventAlarmSchedulableContextually(sampleEvent, baseYearData2026, 15, clockFixed, duplicateBands)
        )
    }

    @Test
    fun testMismatchingStageInPassedEventsList_returnsFalse() {
        val clockFixed = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneId.of("UTC"))
        val modifiedEventInList = sampleEvent.copy(stage = "Rock Stage")

        assertFalse("Mismatching stage in passed event must cause alarm check to return false",
            FestivalDataValidator.isEventAlarmSchedulableContextually(sampleEvent, baseYearData2026, 15, clockFixed, listOf(sampleBand), listOf(modifiedEventInList))
        )
    }

    @Test
    fun testMismatchingTypeInPassedEventsList_returnsFalse() {
        val clockFixed = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneId.of("UTC"))
        val modifiedEventInList = sampleEvent.copy(type = EventType.SIGNING)

        assertFalse("Mismatching event type in passed event must cause alarm check to return false",
            FestivalDataValidator.isEventAlarmSchedulableContextually(sampleEvent, baseYearData2026, 15, clockFixed, listOf(sampleBand), listOf(modifiedEventInList))
        )
    }

    @Test
    fun testMismatchingDayDateInPassedEventsList_returnsFalse() {
        val clockFixed = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneId.of("UTC"))
        val modifiedEventInList = sampleEvent.copy(dayDate = "2026-07-02")

        assertFalse("Mismatching dayDate in passed event must cause alarm check to return false",
            FestivalDataValidator.isEventAlarmSchedulableContextually(sampleEvent, baseYearData2026, 15, clockFixed, listOf(sampleBand), listOf(modifiedEventInList))
        )
    }

    @Test
    fun testAlarmContextual_checksDstSpringForwardAndAutumnFallBack() {
        val dstGapEvent = FestivalEvent(
            eventId = "evt_rhz_2027_dst_gap_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            dayDate = "2027-03-28",
            status = EventStatus.SCHEDULED,
            startTime = LocalDateTime.of(2027, 3, 28, 2, 30),
            endTime = LocalDateTime.of(2027, 3, 28, 3, 30)
        )

        val yearData2027 = baseYearData2026.copy(
            festivalId = "rhz-2027",
            year = 2027,
            startDate = "2027-03-25",
            endDate = "2027-03-30",
            timeZone = "Europe/Berlin",
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(dstGapEvent.eventId)
        )

        val clockFixed = Clock.fixed(Instant.parse("2027-03-01T10:00:00Z"), ZoneId.of("UTC"))

        assertFalse("DST Spring Forward gap local time must not be schedulable",
            FestivalDataValidator.isEventAlarmSchedulableContextually(dstGapEvent, yearData2027, 15, clockFixed)
        )
    }

    @Test
    fun testDstAmbiguityInStartTime_returnsFalse() {
        val dstAmbiguousStartEvent = FestivalEvent(
            eventId = "evt_rhz_2027_dst_ambig_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            dayDate = "2027-10-31",
            status = EventStatus.SCHEDULED,
            startTime = LocalDateTime.of(2027, 10, 31, 2, 30),
            endTime = LocalDateTime.of(2027, 10, 31, 3, 30)
        )

        val yearData2027 = baseYearData2026.copy(
            festivalId = "rhz-2027",
            year = 2027,
            startDate = "2027-10-25",
            endDate = "2027-11-02",
            timeZone = "Europe/Berlin",
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(dstAmbiguousStartEvent.eventId)
        )

        val clockFixed = Clock.fixed(Instant.parse("2027-10-01T10:00:00Z"), ZoneId.of("UTC"))

        assertFalse("DST Fall Back ambiguity in startTime must cause alarm check to return false",
            FestivalDataValidator.isEventAlarmSchedulableContextually(dstAmbiguousStartEvent, yearData2027, 15, clockFixed)
        )
    }

    @Test
    fun testDstAmbiguityInEndTime_returnsFalse() {
        val dstAmbiguousEndEvent = FestivalEvent(
            eventId = "evt_rhz_2027_dst_ambig_2",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            dayDate = "2027-10-31",
            status = EventStatus.SCHEDULED,
            startTime = LocalDateTime.of(2027, 10, 31, 1, 30),
            endTime = LocalDateTime.of(2027, 10, 31, 2, 30)
        )

        val yearData2027 = baseYearData2026.copy(
            festivalId = "rhz-2027",
            year = 2027,
            startDate = "2027-10-25",
            endDate = "2027-11-02",
            timeZone = "Europe/Berlin",
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(dstAmbiguousEndEvent.eventId)
        )

        val clockFixed = Clock.fixed(Instant.parse("2027-10-01T10:00:00Z"), ZoneId.of("UTC"))

        assertFalse("DST Fall Back ambiguity in endTime must cause alarm check to return false",
            FestivalDataValidator.isEventAlarmSchedulableContextually(dstAmbiguousEndEvent, yearData2027, 15, clockFixed)
        )
    }

    @Test
    fun testValidTimesBeforeAndAfterDst_returnsTrue() {
        val validWinterEvent = FestivalEvent(
            eventId = "evt_rhz_2027_band_heavysaurus_live_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            dayDate = "2027-12-10",
            status = EventStatus.SCHEDULED,
            startTime = LocalDateTime.of(2027, 12, 10, 15, 0),
            endTime = LocalDateTime.of(2027, 12, 10, 16, 0)
        )

        val yearData2027 = baseYearData2026.copy(
            festivalId = "rhz-2027",
            year = 2027,
            startDate = "2027-12-08",
            endDate = "2027-12-12",
            timeZone = "Europe/Berlin",
            bandIds = listOf("band_heavysaurus"),
            eventIds = listOf(validWinterEvent.eventId)
        )

        val clockFixed = Clock.fixed(Instant.parse("2027-12-01T10:00:00Z"), ZoneId.of("UTC"))

        assertTrue("Valid time unambiguously outside DST transitions must return true",
            FestivalDataValidator.isEventAlarmSchedulableContextually(validWinterEvent, yearData2027, 15, clockFixed)
        )
    }

    @Test
    fun testAlarmContextual_unassignedBandInYearData_returnsFalse() {
        val event = sampleEvent.copy(bandId = "band_unassigned")
        val clockFixed = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneId.of("UTC"))

        assertFalse("Event with bandId not in yearData.bandIds must return false for alarm eligibility",
            FestivalDataValidator.isEventAlarmSchedulableContextually(event, baseYearData2026, 15, clockFixed)
        )
    }

    @Test
    fun testAlarmContextual_mismatchedEventsList_returnsFalse() {
        val modifiedEventInList = sampleEvent.copy(startTime = LocalDateTime.of(2026, 7, 1, 18, 0))
        val clockFixed = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneId.of("UTC"))

        assertFalse("When passed events list has mismatching details for the eventId, alarm scheduling must return false",
            FestivalDataValidator.isEventAlarmSchedulableContextually(sampleEvent, baseYearData2026, 15, clockFixed, listOf(sampleBand), listOf(modifiedEventInList))
        )
    }

    @Test
    fun testOldReplacementDirectionInCompatMode_returnsSuccessWithWarning() {
        val scheduledEvent = FestivalEvent(
            eventId = "evt_rhz_2026_scheduled",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            status = EventStatus.SCHEDULED,
            startTime = LocalDateTime.of(2026, 7, 2, 18, 0),
            endTime = LocalDateTime.of(2026, 7, 2, 19, 0),
            replacedEventId = "evt_rhz_2026_cancelled"
        )

        val cancelledEvent = FestivalEvent(
            eventId = "evt_rhz_2026_cancelled",
            bandId = "band_soulbound",
            festivalId = "rhz-2026",
            stage = "Rock Stage",
            status = EventStatus.CANCELLED,
            startTime = LocalDateTime.of(2026, 7, 2, 18, 0),
            endTime = LocalDateTime.of(2026, 7, 2, 19, 0)
        )

        val yearData = baseYearData2026.copy(
            bandIds = listOf("band_heavysaurus", "band_soulbound"),
            eventIds = listOf(scheduledEvent.eventId, cancelledEvent.eventId)
        )

        val bands = listOf(Band(bandId = "band_heavysaurus", name = "Heavysaurus"), Band(bandId = "band_soulbound", name = "Soulbound"))

        val resultCompat = FestivalDataValidator.validate(yearData, bands, listOf(scheduledEvent, cancelledEvent), strictMode = false)
        assertTrue("Active replacement event pointing to CANCELLED event in compat mode must be accepted with warning: $resultCompat", resultCompat is ValidationResult.Success)
        val warnings = (resultCompat as ValidationResult.Success).warnings
        assertTrue("Warning for reverse replacement reference expected", warnings.any { it.contains("Umgekehrte Ersatzreferenz") })

        val resultStrict = FestivalDataValidator.validate(yearData, bands, listOf(scheduledEvent, cancelledEvent), strictMode = true, registry = registry)
        assertTrue("Active replacement event pointing to CANCELLED event in strictMode must be rejected: $resultStrict", resultStrict is ValidationResult.Error)
    }

    @Test
    fun testLinkingTwoActiveEvents_returnsErrorInBothModes() {
        val scheduledEvent1 = FestivalEvent(
            eventId = "evt_rhz_2026_scheduled_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            status = EventStatus.SCHEDULED,
            startTime = LocalDateTime.of(2026, 7, 2, 18, 0),
            endTime = LocalDateTime.of(2026, 7, 2, 19, 0),
            replacedEventId = "evt_rhz_2026_scheduled_2"
        )

        val scheduledEvent2 = FestivalEvent(
            eventId = "evt_rhz_2026_scheduled_2",
            bandId = "band_soulbound",
            festivalId = "rhz-2026",
            stage = "Rock Stage",
            status = EventStatus.SCHEDULED,
            startTime = LocalDateTime.of(2026, 7, 2, 19, 15),
            endTime = LocalDateTime.of(2026, 7, 2, 20, 0)
        )

        val yearData = baseYearData2026.copy(
            bandIds = listOf("band_heavysaurus", "band_soulbound"),
            eventIds = listOf(scheduledEvent1.eventId, scheduledEvent2.eventId)
        )

        val bands = listOf(Band(bandId = "band_heavysaurus", name = "Heavysaurus"), Band(bandId = "band_soulbound", name = "Soulbound"))

        val compatResult = FestivalDataValidator.validate(yearData, bands, listOf(scheduledEvent1, scheduledEvent2), strictMode = false)
        assertTrue("Linking two active events must return Error even in compat mode", compatResult is ValidationResult.Error)

        val strictResult = FestivalDataValidator.validate(yearData, bands, listOf(scheduledEvent1, scheduledEvent2), strictMode = true, registry = registry)
        assertTrue("Linking two active events must return Error in strictMode", strictResult is ValidationResult.Error)
    }

    @Test
    fun testUnassignedBandInRegistry_isRejectedInStrictMode() {
        val yearData = baseYearData2026.copy(
            bandIds = listOf("band_unregistered_in_registry"),
            eventIds = emptyList()
        )

        val result = FestivalDataValidator.validate(yearData, emptyList(), emptyList(), strictMode = true, registry = registry)
        assertTrue("Band ID in yearData.bandIds that is missing from registry must be rejected in strictMode", result is ValidationResult.Error)
    }

    @Test
    fun testUnregisteredBandWithoutEventInBandsAndYearData_isRejectedInStrictMode() {
        val unregBand = Band(bandId = "band_unregistered_no_event", name = "Unregistered Band")
        val yearData = baseYearData2026.copy(
            bandIds = listOf("band_unregistered_no_event"),
            eventIds = emptyList()
        )

        val result = FestivalDataValidator.validate(yearData, listOf(unregBand), emptyList(), strictMode = true, registry = registry)
        assertTrue("Unregistered band in yearData.bandIds must be rejected in strictMode even without events", result is ValidationResult.Error)
    }

    @Test
    fun testMixedCompleteAndIncompleteRunningOrder_isAcceptedInStrictMode_whenNotFullRunningOrder() {
        val band1 = Band(bandId = "band_heavysaurus", name = "Heavysaurus")
        val band2 = Band(bandId = "band_soulbound", name = "Soulbound")

        val scheduledEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_heavysaurus_live_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            stage = "Dark Stage",
            status = EventStatus.SCHEDULED,
            startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
            endTime = LocalDateTime.of(2026, 7, 1, 16, 15)
        )

        val announcedEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_soulbound_live_1",
            bandId = "band_soulbound",
            festivalId = "rhz-2026",
            status = EventStatus.ANNOUNCED,
            startTime = null,
            endTime = null,
            stage = null
        )

        val yearData = baseYearData2026.copy(
            programStatus = ProgramStatus.PARTIALLY_SCHEDULED,
            bandIds = listOf("band_heavysaurus", "band_soulbound"),
            eventIds = listOf(scheduledEvent.eventId, announcedEvent.eventId)
        )

        val result = FestivalDataValidator.validate(yearData, listOf(band1, band2), listOf(scheduledEvent, announcedEvent), strictMode = true, registry = registry)
        assertTrue("Mixed scheduled and announced events in PARTIALLY_SCHEDULED status must be accepted in strictMode: $result", result is ValidationResult.Success)
    }
}

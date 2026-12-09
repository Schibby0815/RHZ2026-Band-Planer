package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.EventStatus
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalDataValidator
import com.rhz2026bandplaner.data.FestivalEvent
import com.rhz2026bandplaner.data.FestivalYearData
import com.rhz2026bandplaner.data.ProgramStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class FestivalTimeZoneSafetyTest {

    private val berlinZone = ZoneId.of("Europe/Berlin")

    private fun createValidYearData(
        year: Int,
        startDate: String,
        endDate: String,
        bandId: String = "band_test",
        eventId: String = "evt_rhz_${year}_band_test_live_1",
    ): FestivalYearData {
        val festId = "rhz-$year"
        return FestivalYearData(
            festivalId = festId,
            year = year,
            name = "ROCKHARZ $year",
            startDate = startDate,
            endDate = endDate,
            timeZone = "Europe/Berlin",
            programStatus = ProgramStatus.FULL_RUNNING_ORDER,
            bandIds = listOf(bandId),
            eventIds = listOf(eventId),
            themePresetId = "theme_test",
            dataVersion = 1,
            publishedAt = "${year}-01-01T00:00:00Z",
            sources = emptyList()
        )
    }

    private fun createValidEvent(
        year: Int,
        startTime: LocalDateTime,
        endTime: LocalDateTime,
        dayDate: String? = null,
        bandId: String = "band_test",
        eventId: String = "evt_rhz_${year}_band_test_live_1",
    ): FestivalEvent {
        val festId = "rhz-$year"
        val derivedDay = dayDate ?: FestivalDataValidator.deriveFestivalDay(startTime).toString()
        return FestivalEvent(
            eventId = eventId,
            bandId = bandId,
            festivalId = festId,
            type = EventType.BAND,
            dayDate = derivedDay,
            startTime = startTime,
            endTime = endTime,
            stage = "Infield Stage",
            status = EventStatus.SCHEDULED,
            replacedEventId = null,
            sources = emptyList()
        )
    }

    // 1. Nicht existierende Startzeit während der Frühlings-Zeitumstellung (Gap) mit Kontrollfall
    @Test
    fun testNonExistentStartTime_duringSpringDstShift_isBlockedFromAlarmScheduling() {
        val year = 2026
        // Am 29. März 2026 springt die Zeit in Europe/Berlin von 02:00 auf 03:00.
        // 02:30 Uhr existiert in lokaler Zeit NICHT!
        val nonExistentStart = LocalDateTime.of(year, 3, 29, 2, 30)
        val validEnd = LocalDateTime.of(year, 3, 29, 3, 30)

        val yearData = createValidYearData(year, "2026-03-27", "2026-03-30")
        val event = createValidEvent(year, nonExistentStart, validEnd)

        val fixedClock = Clock.fixed(Instant.parse("2026-03-01T00:00:00Z"), berlinZone)

        val isSchedulable = FestivalDataValidator.isEventAlarmSchedulableContextually(
            event = event,
            yearData = yearData,
            reminderMinutes = 15,
            clock = fixedClock
        )

        assertFalse("Nicht existierende Startzeit während Frühlings-Zeitumstellung muss von Alarmplanung ausgeschlossen werden", isSchedulable)

        // Gültiger Kontrollfall im identischen Kontext (eindeutige Startzeit 03:30)
        val validControlStart = LocalDateTime.of(year, 3, 29, 3, 30)
        val validControlEnd = LocalDateTime.of(year, 3, 29, 4, 30)
        val controlEvent = createValidEvent(year, validControlStart, validControlEnd)
        val isControlSchedulable = FestivalDataValidator.isEventAlarmSchedulableContextually(
            event = controlEvent,
            yearData = yearData,
            reminderMinutes = 15,
            clock = fixedClock
        )
        assertTrue("Kontrollfall mit eindeutiger Startzeit (03:30) im selben Frühlings-DST-Kontext muss alarmberechtigt sein", isControlSchedulable)
    }

    // 2. Nicht existierende Endzeit während der Frühlings-Zeitumstellung (Gap) mit Kontrollfall
    @Test
    fun testNonExistentEndTime_duringSpringDstShift_isBlockedFromAlarmScheduling() {
        val year = 2026
        val validStart = LocalDateTime.of(year, 3, 29, 1, 30)
        val nonExistentEnd = LocalDateTime.of(year, 3, 29, 2, 30)

        val yearData = createValidYearData(year, "2026-03-27", "2026-03-30")
        val event = createValidEvent(year, validStart, nonExistentEnd)

        val fixedClock = Clock.fixed(Instant.parse("2026-03-01T00:00:00Z"), berlinZone)

        val isSchedulable = FestivalDataValidator.isEventAlarmSchedulableContextually(
            event = event,
            yearData = yearData,
            reminderMinutes = 15,
            clock = fixedClock
        )

        assertFalse("Nicht existierende Endzeit während Frühlings-Zeitumstellung muss von Alarmplanung ausgeschlossen werden", isSchedulable)

        // Gültiger Kontrollfall im identischen Kontext (eindeutige Endzeit 03:30)
        val validControlEnd = LocalDateTime.of(year, 3, 29, 3, 30)
        val controlEvent = createValidEvent(year, validStart, validControlEnd)
        val isControlSchedulable = FestivalDataValidator.isEventAlarmSchedulableContextually(
            event = controlEvent,
            yearData = yearData,
            reminderMinutes = 15,
            clock = fixedClock
        )
        assertTrue("Kontrollfall mit eindeutiger Endzeit (03:30) im selben Frühlings-DST-Kontext muss alarmberechtigt sein", isControlSchedulable)
    }

    // 3. Mehrdeutige Startzeit während der Herbst-Zeitumstellung (Overlap) mit Kontrollfall
    @Test
    fun testAmbiguousStartTime_duringAutumnDstShift_isBlockedFromAlarmScheduling() {
        val year = 2026
        // Am 25. Oktober 2026 springt die Zeit in Europe/Berlin von 03:00 zurück auf 02:00.
        // 02:30 Uhr existiert DOPPELT (in CEST +02:00 und in CET +01:00).
        val ambiguousStart = LocalDateTime.of(year, 10, 25, 2, 30)
        val validEnd = LocalDateTime.of(year, 10, 25, 3, 30)

        val yearData = createValidYearData(year, "2026-10-23", "2026-10-26")
        val event = createValidEvent(year, ambiguousStart, validEnd)

        val fixedClock = Clock.fixed(Instant.parse("2026-10-01T00:00:00Z"), berlinZone)

        val isSchedulable = FestivalDataValidator.isEventAlarmSchedulableContextually(
            event = event,
            yearData = yearData,
            reminderMinutes = 15,
            clock = fixedClock
        )

        assertFalse("Mehrdeutige Startzeit während Herbst-Zeitumstellung muss von Alarmplanung ausgeschlossen werden", isSchedulable)

        // Gültiger Kontrollfall im identischen Kontext (eindeutige Startzeit 03:30)
        val validControlStart = LocalDateTime.of(year, 10, 25, 3, 30)
        val validControlEnd = LocalDateTime.of(year, 10, 25, 4, 30)
        val controlEvent = createValidEvent(year, validControlStart, validControlEnd)
        val isControlSchedulable = FestivalDataValidator.isEventAlarmSchedulableContextually(
            event = controlEvent,
            yearData = yearData,
            reminderMinutes = 15,
            clock = fixedClock
        )
        assertTrue("Kontrollfall mit eindeutiger Startzeit (03:30) im selben Herbst-DST-Kontext muss alarmberechtigt sein", isControlSchedulable)
    }

    // 4. Mehrdeutige Endzeit während der Herbst-Zeitumstellung (Overlap) mit Kontrollfall
    @Test
    fun testAmbiguousEndTime_duringAutumnDstShift_isBlockedFromAlarmScheduling() {
        val year = 2026
        val validStart = LocalDateTime.of(year, 10, 25, 1, 30)
        val ambiguousEnd = LocalDateTime.of(year, 10, 25, 2, 30)

        val yearData = createValidYearData(year, "2026-10-23", "2026-10-26")
        val event = createValidEvent(year, validStart, ambiguousEnd)

        val fixedClock = Clock.fixed(Instant.parse("2026-10-01T00:00:00Z"), berlinZone)

        val isSchedulable = FestivalDataValidator.isEventAlarmSchedulableContextually(
            event = event,
            yearData = yearData,
            reminderMinutes = 15,
            clock = fixedClock
        )

        assertFalse("Mehrdeutige Endzeit während Herbst-Zeitumstellung muss von Alarmplanung ausgeschlossen werden", isSchedulable)

        // Gültiger Kontrollfall im identischen Kontext (eindeutige Endzeit 03:30)
        val validControlEnd = LocalDateTime.of(year, 10, 25, 3, 30)
        val controlEvent = createValidEvent(year, validStart, validControlEnd)
        val isControlSchedulable = FestivalDataValidator.isEventAlarmSchedulableContextually(
            event = controlEvent,
            yearData = yearData,
            reminderMinutes = 15,
            clock = fixedClock
        )
        assertTrue("Kontrollfall mit eindeutiger Endzeit (03:30) im selben Herbst-DST-Kontext muss alarmberechtigt sein", isControlSchedulable)
    }

    // 5. Gültige eindeutige Uhrzeiten unmittelbar davor und danach bei beiden Zeitumstellungen
    @Test
    fun testValidUnambiguousTimes_beforeAndAfterDstTransitions() {
        val year = 2026

        // Frühlingsumstellung: Unmittelbar davor (29. März 01:55 -> 01:59)
        val springImmediateBeforeStart = LocalDateTime.of(year, 3, 29, 1, 55)
        val springImmediateBeforeEnd = LocalDateTime.of(year, 3, 29, 1, 59)
        val yearDataSpring = createValidYearData(year, "2026-03-27", "2026-03-30")
        val eventSpringBefore = createValidEvent(year, springImmediateBeforeStart, springImmediateBeforeEnd)
        val clockSpring = Clock.fixed(Instant.parse("2026-03-01T00:00:00Z"), berlinZone)
        assertTrue("Unmittelbar vor Frühlingsumstellung muss alarmberechtigt sein",
            FestivalDataValidator.isEventAlarmSchedulableContextually(eventSpringBefore, yearDataSpring, 15, clockSpring))

        // Frühlingsumstellung: Unmittelbar danach (29. März 03:00 -> 03:45)
        val springImmediateAfterStart = LocalDateTime.of(year, 3, 29, 3, 0)
        val springImmediateAfterEnd = LocalDateTime.of(year, 3, 29, 3, 45)
        val eventSpringAfter = createValidEvent(year, springImmediateAfterStart, springImmediateAfterEnd)
        assertTrue("Unmittelbar nach Frühlingsumstellung muss alarmberechtigt sein",
            FestivalDataValidator.isEventAlarmSchedulableContextually(eventSpringAfter, yearDataSpring, 15, clockSpring))

        // Herbstumstellung: Unmittelbar davor (25. Oktober 01:00 -> 01:55)
        val autumnImmediateBeforeStart = LocalDateTime.of(year, 10, 25, 1, 0)
        val autumnImmediateBeforeEnd = LocalDateTime.of(year, 10, 25, 1, 55)
        val yearDataAutumn = createValidYearData(year, "2026-10-23", "2026-10-27")
        val eventAutumnBefore = createValidEvent(year, autumnImmediateBeforeStart, autumnImmediateBeforeEnd)
        val clockAutumn = Clock.fixed(Instant.parse("2026-10-01T00:00:00Z"), berlinZone)
        assertTrue("Unmittelbar vor Herbstumstellung muss alarmberechtigt sein",
            FestivalDataValidator.isEventAlarmSchedulableContextually(eventAutumnBefore, yearDataAutumn, 15, clockAutumn))

        // Herbstumstellung: Unmittelbar danach (25. Oktober 03:00 -> 03:45)
        val autumnImmediateAfterStart = LocalDateTime.of(year, 10, 25, 3, 0)
        val autumnImmediateAfterEnd = LocalDateTime.of(year, 10, 25, 3, 45)
        val eventAutumnAfter = createValidEvent(year, autumnImmediateAfterStart, autumnImmediateAfterEnd)
        assertTrue("Unmittelbar nach Herbstumstellung muss alarmberechtigt sein",
            FestivalDataValidator.isEventAlarmSchedulableContextually(eventAutumnAfter, yearDataAutumn, 15, clockAutumn))
    }

    // 6. Endzeit vor der Startzeit (inverser Zeitabstand) wird strikt abgelehnt
    @Test
    fun testEndTimeBeforeStartTime_isRejectedFromAlarmScheduling() {
        val year = 2026
        val start = LocalDateTime.of(year, 7, 1, 16, 0)
        val endBeforeStart = LocalDateTime.of(year, 7, 1, 15, 0) // Endzeit liegt VOR Startzeit!

        val yearData = createValidYearData(year, "2026-07-01", "2026-07-04")
        val event = createValidEvent(year, start, endBeforeStart)

        val fixedClock = Clock.fixed(Instant.parse("2026-06-01T00:00:00Z"), berlinZone)

        val isSchedulable = FestivalDataValidator.isEventAlarmSchedulableContextually(
            event = event,
            yearData = yearData,
            reminderMinutes = 15,
            clock = fixedClock
        )

        assertFalse("Endzeit vor der Startzeit muss strikt abgelehnt werden", isSchedulable)
    }

    // 7. Exakte Tagesgrenzprüfung 05:59:59 vs 06:00:00
    @Test
    fun testExactCutoffBoundaries_at055959_and_060000() {
        // 05:59:59 am 02.07.2026 -> gehört zum 01.07.2026
        val time559 = LocalDateTime.of(2026, 7, 2, 5, 59, 59)
        val day559 = FestivalDataValidator.deriveFestivalDay(time559)
        assertEquals("2026-07-01", day559.toString())

        // 06:00:00 am 02.07.2026 -> gehört zum 02.07.2026
        val time600 = LocalDateTime.of(2026, 7, 2, 6, 0, 0)
        val day600 = FestivalDataValidator.deriveFestivalDay(time600)
        assertEquals("2026-07-02", day600.toString())
    }

    // 8. Identische Start- und Endzeit
    @Test
    fun testIdenticalStartAndEndTime_isRejected() {
        val year = 2026
        val start = LocalDateTime.of(year, 7, 1, 15, 30)
        val identicalEnd = LocalDateTime.of(year, 7, 1, 15, 30)

        val yearData = createValidYearData(year, "2026-07-01", "2026-07-04")
        val event = createValidEvent(year, start, identicalEnd)

        val fixedClock = Clock.fixed(Instant.parse("2026-06-01T00:00:00Z"), berlinZone)

        val isSchedulable = FestivalDataValidator.isEventAlarmSchedulableContextually(
            event = event,
            yearData = yearData,
            reminderMinutes = 15,
            clock = fixedClock
        )

        assertFalse("Identische Start- und Endzeit muss von Alarmplanung ausgeschlossen werden", isSchedulable)
    }

    // 9. Auftritte über Mitternacht
    @Test
    fun testOverMidnightPerformance_handling() {
        val year = 2026
        val startMidnight = LocalDateTime.of(year, 7, 1, 23, 30)
        val endMidnight = LocalDateTime.of(year, 7, 2, 0, 45)

        val yearData = createValidYearData(year, "2026-07-01", "2026-07-04")
        val event = createValidEvent(year, startMidnight, endMidnight)

        val fixedClock = Clock.fixed(Instant.parse("2026-06-01T00:00:00Z"), berlinZone)

        val isSchedulable = FestivalDataValidator.isEventAlarmSchedulableContextually(
            event = event,
            yearData = yearData,
            reminderMinutes = 15,
            clock = fixedClock
        )

        assertTrue("Auftritt über Mitternacht muss valide und alarmberechtigt sein", isSchedulable)
    }
}

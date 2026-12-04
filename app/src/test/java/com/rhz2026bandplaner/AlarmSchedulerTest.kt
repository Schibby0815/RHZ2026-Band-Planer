package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalBand
import com.rhz2026bandplaner.logic.AlarmDelegate
import com.rhz2026bandplaner.logic.AlarmScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

class AlarmSchedulerTest {

    private class FakeAlarmDelegate : AlarmDelegate {
        data class ScheduledAlarm(
            val band: FestivalBand,
            val triggerTimeEpochMilli: Long,
            val minutesBefore: Int,
            val isExact: Boolean = true,
        )

        val scheduledAlarms = mutableMapOf<String, ScheduledAlarm>()
        val canceledBandIds = mutableSetOf<String>()

        override fun schedule(band: FestivalBand, triggerTimeEpochMilli: Long, minutesBefore: Int, isExact: Boolean) {
            scheduledAlarms[band.id] = ScheduledAlarm(band, triggerTimeEpochMilli, minutesBefore, isExact)
            canceledBandIds.remove(band.id)
        }

        override fun cancel(band: FestivalBand) {
            scheduledAlarms.remove(band.id)
            canceledBandIds.add(band.id)
        }
    }

    private val festivalZone = ZoneId.of("Europe/Berlin")

    private val testBand1 = FestivalBand(
        id = "test_1",
        name = "Alpha Band",
        stage = "Dark Stage",
        startTime = LocalDateTime.of(2026, 7, 1, 15, 0),
        endTime = LocalDateTime.of(2026, 7, 1, 16, 0),
        type = EventType.BAND,
    )

    private val testBand2 = FestivalBand(
        id = "test_2",
        name = "Beta Band",
        stage = "Rock Stage",
        startTime = LocalDateTime.of(2026, 7, 1, 18, 0),
        endTime = LocalDateTime.of(2026, 7, 1, 19, 0),
        type = EventType.BAND,
    )

    private val testBands = listOf(testBand1, testBand2)

    // Feste Testzeit: 01. Juli 2026, 10:00 Uhr Berlin-Zeit (08:00 UTC)
    private val futureFixedClock = Clock.fixed(
        Instant.parse("2026-07-01T08:00:00Z"),
        festivalZone,
    )

    @Test
    fun validFavorite_schedulesAlarmCorrectly() {
        val delegate = FakeAlarmDelegate()
        val scheduler = AlarmScheduler(delegate, futureFixedClock)

        scheduler.reconcile(
            allBands = testBands,
            favoriteBandIds = setOf("test_1"),
            reminderMinutes = 15,
        )

        assertTrue(delegate.scheduledAlarms.containsKey("test_1"))
        val alarm = delegate.scheduledAlarms["test_1"]!!
        assertEquals(15, alarm.minutesBefore)

        // 15:00 Berlin Zeit - 15 Min = 14:45 Berlin Zeit -> 12:45 UTC
        val expectedTrigger = Instant.parse("2026-07-01T12:45:00Z").toEpochMilli()
        assertEquals(expectedTrigger, alarm.triggerTimeEpochMilli)

        assertTrue(delegate.canceledBandIds.contains("test_2"))
        assertFalse(delegate.scheduledAlarms.containsKey("test_2"))
    }

    @Test
    fun initiallyDenied_favoritesSet_laterGranted_schedulesSavedReminder() {
        val delegate = FakeAlarmDelegate()
        val scheduler = AlarmScheduler(delegate, futureFixedClock)

        // Step 1: Benachrichtigungen zunächst gesperrt
        scheduler.reconcile(
            allBands = testBands,
            favoriteBandIds = setOf("test_1"),
            reminderMinutes = 10,
            isNotificationPermitted = false,
        )

        // Es dürfen keine Alarme aktiv sein
        assertTrue(delegate.scheduledAlarms.isEmpty())
        assertTrue(delegate.canceledBandIds.contains("test_1"))

        // Step 2: Benachrichtigungen später erlaubt
        scheduler.reconcile(
            allBands = testBands,
            favoriteBandIds = setOf("test_1"),
            reminderMinutes = 10,
            isNotificationPermitted = true,
        )

        // Favorit test_1 wird automatisch mit den gewünschten 10 Min Vorlauf eingeplant
        assertTrue(delegate.scheduledAlarms.containsKey("test_1"))
        assertEquals(10, delegate.scheduledAlarms["test_1"]?.minutesBefore)
    }

    @Test
    fun tenMinutesSetting_preservedThroughPermissionFlow() {
        val delegate = FakeAlarmDelegate()
        val scheduler = AlarmScheduler(delegate, futureFixedClock)

        // Vorlaufzeit 10 Minuten gewählt bei noch fehlender Berechtigung
        val chosenReminderMinutes = 10
        scheduler.reconcile(
            allBands = testBands,
            favoriteBandIds = setOf("test_1"),
            reminderMinutes = chosenReminderMinutes,
            isNotificationPermitted = false,
        )

        // Nach Erteilung der Freigabe wird der exakte 10-Minuten-Wert verwendet
        scheduler.reconcile(
            allBands = testBands,
            favoriteBandIds = setOf("test_1"),
            reminderMinutes = chosenReminderMinutes,
            isNotificationPermitted = true,
        )

        val scheduled = delegate.scheduledAlarms["test_1"]
        assertEquals(10, scheduled?.minutesBefore)

        // 15:00 Berlin - 10 Min = 14:50 Berlin -> 12:50 UTC
        val expectedTrigger = Instant.parse("2026-07-01T12:50:00Z").toEpochMilli()
        assertEquals(expectedTrigger, scheduled?.triggerTimeEpochMilli)
    }

    @Test
    fun explicitlyDisabledReminders_stayDisabledAfterGrant() {
        val delegate = FakeAlarmDelegate()
        val scheduler = AlarmScheduler(delegate, futureFixedClock)

        // Wecker explizit auf -1 ("aus") gestellt
        scheduler.reconcile(
            allBands = testBands,
            favoriteBandIds = setOf("test_1"),
            reminderMinutes = -1,
            isNotificationPermitted = true,
        )

        assertTrue(delegate.scheduledAlarms.isEmpty())
        assertTrue(delegate.canceledBandIds.contains("test_1"))
    }

    @Test
    fun exactAlarmDeniedAndLaterGranted_updatesExactState() {
        val delegate = FakeAlarmDelegate()
        val scheduler = AlarmScheduler(delegate, futureFixedClock)

        // Step 1: Exakte Alarme nicht erlaubt -> Ungenauer Wecker-Ersatz wird verwendet
        scheduler.reconcile(
            allBands = testBands,
            favoriteBandIds = setOf("test_1"),
            reminderMinutes = 15,
            isNotificationPermitted = true,
            isExactAlarmPermitted = false,
        )

        assertTrue(delegate.scheduledAlarms.containsKey("test_1"))
        assertFalse(delegate.scheduledAlarms["test_1"]!!.isExact)

        // Step 2: Exakte Alarme nachträglich in Einstellungen freigegeben
        scheduler.reconcile(
            allBands = testBands,
            favoriteBandIds = setOf("test_1"),
            reminderMinutes = 15,
            isNotificationPermitted = true,
            isExactAlarmPermitted = true,
        )

        assertTrue(delegate.scheduledAlarms.containsKey("test_1"))
        assertTrue(delegate.scheduledAlarms["test_1"]!!.isExact)
    }

    @Test
    fun removedFavorite_cancelsAlarm() {
        val delegate = FakeAlarmDelegate()
        val scheduler = AlarmScheduler(delegate, futureFixedClock)

        scheduler.reconcile(testBands, setOf("test_1"), 15)
        assertTrue(delegate.scheduledAlarms.containsKey("test_1"))

        scheduler.reconcile(testBands, emptySet(), 15)
        assertNull(delegate.scheduledAlarms["test_1"])
        assertTrue(delegate.canceledBandIds.contains("test_1"))
    }

    @Test
    fun reminderMinutesChange_updatesScheduledAlarm() {
        val delegate = FakeAlarmDelegate()
        val scheduler = AlarmScheduler(delegate, futureFixedClock)

        scheduler.reconcile(testBands, setOf("test_1"), 15)
        val expectedTrigger15 = Instant.parse("2026-07-01T12:45:00Z").toEpochMilli()
        assertEquals(expectedTrigger15, delegate.scheduledAlarms["test_1"]?.triggerTimeEpochMilli)

        scheduler.reconcile(testBands, setOf("test_1"), 30)
        val expectedTrigger30 = Instant.parse("2026-07-01T12:30:00Z").toEpochMilli()
        assertEquals(30, delegate.scheduledAlarms["test_1"]?.minutesBefore)
        assertEquals(expectedTrigger30, delegate.scheduledAlarms["test_1"]?.triggerTimeEpochMilli)
    }

    @Test
    fun pastTriggerTime_doesNotScheduleAlarm() {
        val delegate = FakeAlarmDelegate()

        val pastFixedClock = Clock.fixed(
            Instant.parse("2026-07-01T12:50:00Z"),
            festivalZone,
        )
        val scheduler = AlarmScheduler(delegate, pastFixedClock)

        scheduler.reconcile(testBands, setOf("test_1"), 15)

        assertFalse(delegate.scheduledAlarms.containsKey("test_1"))
        assertTrue(delegate.canceledBandIds.contains("test_1"))
    }

    @Test
    fun repeatedCalls_maintainCorrectStateAndDoNotDuplicate() {
        val delegate = FakeAlarmDelegate()
        val scheduler = AlarmScheduler(delegate, futureFixedClock)

        repeat(10) {
            scheduler.reconcile(testBands, setOf("test_1"), 15)
        }

        assertEquals(1, delegate.scheduledAlarms.size)
        assertTrue(delegate.scheduledAlarms.containsKey("test_1"))
        assertEquals(1, delegate.canceledBandIds.size)
    }

    @Test
    fun differentDeviceTimezones_produceSameTriggerTime() {
        val originalTz = TimeZone.getDefault()
        val testTimezones = listOf(
            "UTC",
            "America/New_York",
            "Asia/Tokyo",
            "Europe/Berlin",
            "Australia/Sydney",
        )

        val expectedTrigger = Instant.parse("2026-07-01T12:45:00Z").toEpochMilli()

        try {
            for (tzId in testTimezones) {
                TimeZone.setDefault(TimeZone.getTimeZone(tzId))

                val delegate = FakeAlarmDelegate()
                val scheduler = AlarmScheduler(delegate, futureFixedClock)

                scheduler.reconcile(testBands, setOf("test_1"), 15)

                val scheduled = delegate.scheduledAlarms["test_1"]
                assertEquals("Mismatch for device timezone $tzId", expectedTrigger, scheduled?.triggerTimeEpochMilli)
            }
        } finally {
            TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun formatNotificationText_beforeStart_returnsExactStartTimeText() {
        // Event 15:00 bis 16:00 Berlin Zeit (Start = 13:00 UTC, Ende = 14:00 UTC)
        val startEpoch = Instant.parse("2026-07-01T13:00:00Z").toEpochMilli()
        val endEpoch = Instant.parse("2026-07-01T14:00:00Z").toEpochMilli()

        // Vorab-Zustellung um 14:45 Berlin (12:45 UTC)
        val nowEpoch = Instant.parse("2026-07-01T12:45:00Z").toEpochMilli()

        val result = formatNotificationText(
            bandName = "Alpha Band",
            stage = "Dark Stage",
            isSigning = false,
            startTimeEpochMilli = startEpoch,
            endTimeEpochMilli = endEpoch,
            nowEpochMilli = nowEpoch,
            zoneId = festivalZone,
        )

        assertNotNull(result)
        assertEquals("Festival Wecker 🎸", result!!.first)
        assertEquals("Alpha Band spielt um 15:00 Uhr auf der Dark Stage!", result.second)
    }

    @Test
    fun formatNotificationText_exactStartTimeBoundary_returnsAlreadyStartedText() {
        val startEpoch = Instant.parse("2026-07-01T13:00:00Z").toEpochMilli()
        val endEpoch = Instant.parse("2026-07-01T14:00:00Z").toEpochMilli()

        // Punktgenaue Zustellung bei Startzeit 15:00 Berlin (13:00 UTC)
        val nowEpoch = Instant.parse("2026-07-01T13:00:00Z").toEpochMilli()

        val result = formatNotificationText(
            bandName = "Alpha Band",
            stage = "Dark Stage",
            isSigning = false,
            startTimeEpochMilli = startEpoch,
            endTimeEpochMilli = endEpoch,
            nowEpochMilli = nowEpoch,
            zoneId = festivalZone,
        )

        assertNotNull(result)
        assertEquals("Alpha Band spielt bereits seit 15:00 Uhr auf der Dark Stage!", result!!.second)
    }

    @Test
    fun formatNotificationText_duringEvent_returnsAlreadyStartedText() {
        val startEpoch = Instant.parse("2026-07-01T13:00:00Z").toEpochMilli()
        val endEpoch = Instant.parse("2026-07-01T14:00:00Z").toEpochMilli()

        // Verspätete Zustellung um 15:15 Berlin (13:15 UTC) -> Während des Auftritts
        val nowEpoch = Instant.parse("2026-07-01T13:15:00Z").toEpochMilli()

        val result = formatNotificationText(
            bandName = "Alpha Band",
            stage = "Dark Stage",
            isSigning = false,
            startTimeEpochMilli = startEpoch,
            endTimeEpochMilli = endEpoch,
            nowEpochMilli = nowEpoch,
            zoneId = festivalZone,
        )

        assertNotNull(result)
        assertEquals("Alpha Band spielt bereits seit 15:00 Uhr auf der Dark Stage!", result!!.second)
    }

    @Test
    fun formatNotificationText_exactEndTimeBoundary_returnsNullToSuppressNotification() {
        val startEpoch = Instant.parse("2026-07-01T13:00:00Z").toEpochMilli()
        val endEpoch = Instant.parse("2026-07-01T14:00:00Z").toEpochMilli()

        // Zustellung exakt zum Event-Ende um 16:00 Berlin (14:00 UTC) -> Unterdrücken
        val nowEpoch = Instant.parse("2026-07-01T14:00:00Z").toEpochMilli()

        val result = formatNotificationText(
            bandName = "Alpha Band",
            stage = "Dark Stage",
            isSigning = false,
            startTimeEpochMilli = startEpoch,
            endTimeEpochMilli = endEpoch,
            nowEpochMilli = nowEpoch,
            zoneId = festivalZone,
        )

        assertNull(result)
    }

    @Test
    fun formatNotificationText_signingSession_formatsCorrectly() {
        val startEpoch = Instant.parse("2026-07-01T13:00:00Z").toEpochMilli()
        val endEpoch = Instant.parse("2026-07-01T13:30:00Z").toEpochMilli()

        // Vorab-Erinnerung für Autogrammstunde um 14:45 Berlin (12:45 UTC)
        val beforeResult = formatNotificationText(
            bandName = "Alpha Band",
            stage = "Signing Area",
            isSigning = true,
            startTimeEpochMilli = startEpoch,
            endTimeEpochMilli = endEpoch,
            nowEpochMilli = Instant.parse("2026-07-01T12:45:00Z").toEpochMilli(),
            zoneId = festivalZone,
        )

        assertNotNull(beforeResult)
        assertEquals("Autogrammstunde ✍️", beforeResult!!.first)
        assertEquals("Die Autogrammstunde von Alpha Band beginnt um 15:00 Uhr (Signing Area)!", beforeResult.second)

        // Während der Autogrammstunde um 15:10 Berlin (13:10 UTC)
        val duringResult = formatNotificationText(
            bandName = "Alpha Band",
            stage = "Signing Area",
            isSigning = true,
            startTimeEpochMilli = startEpoch,
            endTimeEpochMilli = endEpoch,
            nowEpochMilli = Instant.parse("2026-07-01T13:10:00Z").toEpochMilli(),
            zoneId = festivalZone,
        )

        assertNotNull(duringResult)
        assertEquals("Die Autogrammstunde von Alpha Band läuft bereits (seit 15:00 Uhr)!", duringResult!!.second)
    }
}

package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.*
import com.rhz2026bandplaner.logic.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.time.Clock
import java.time.LocalDateTime
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Umfassende Phase-09-Unit-Tests für:
 * - Dynamischen Alarmabgleich (Zeit-, Tages-, Bühnenwechsel, Absage, Ersatzband, erstmalige Terminierung,
 *   Autogrammstunden, entfernte Favoriten, Vorlaufzeit, Wecker aus, Idempotenz)
 * - Zeit- & Jahreslogik (Europe/Berlin, 06:00-Uhr-Tagesgrenze, Nach-Mitternacht, Archivjahre, keine Alarme für Vergangenheit/verstrichene Vorlaufzeit)
 * - Fehlertoleranz, Prozessabbruch & Wiederaufnahme nach Neustart
 * - Konsistenz zwischen active_state.json und security_floor.json im LocalPackageStore
 * - NotificationDeliveryValidator (Live-Prüfung gegen aktives Datenpaket; Unterdrückung veralteter/abgesagter Broadcasts)
 * - BootReceiver-Systemereignisse & Serialisierung mit FavoriteSaveCoordinator
 * - UI-Hinweislogik in ChangeHistoryHelper
 */
class Phase09DynamicAlarmPlanningTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class RecordingAlarmDelegate(
        var failEventIds: Set<String> = emptySet(),
    ) : AlarmDelegate {
        val scheduledCalls = mutableListOf<Triple<FestivalBand, Int, Int>>() // band, minutesBefore, alarmId
        val cancelledEventIds = mutableListOf<String>()
        val activeAlarms = linkedMapOf<String, Pair<FestivalBand, Int>>()

        override fun schedule(
            band: FestivalBand,
            triggerTimeEpochMilli: Long,
            minutesBefore: Int,
            isExact: Boolean,
        ) {
            if (band.id in failEventIds) {
                throw IllegalStateException("Simulierter AlarmManager-Fehler für ${band.id}")
            }
            val alarmId = AlarmIdRegistry.getOrCreateAlarmId(null, band.id)
            scheduledCalls.add(Triple(band, minutesBefore, alarmId))
            activeAlarms[band.id] = Pair(band, minutesBefore)
        }

        override fun cancel(band: FestivalBand) {
            cancelByEventId(band.id)
        }

        override fun cancelByEventId(eventId: String) {
            cancelledEventIds.add(eventId)
            activeAlarms.remove(eventId)
        }

        fun resetCounters() {
            scheduledCalls.clear()
            cancelledEventIds.clear()
        }
    }

    private fun fixedClock(isoBerlinLocal: String): Clock {
        val ldt = LocalDateTime.parse(isoBerlinLocal)
        return Clock.fixed(ldt.atZone(FESTIVAL_ZONE).toInstant(), FESTIVAL_ZONE)
    }

    private fun makeBand(
        id: String,
        name: String = "Testband",
        stage: String = "Dark Stage",
        start: String? = "2027-07-08T18:00:00",
        end: String? = "2027-07-08T19:00:00",
        dayDate: String? = "2027-07-08",
        type: EventType = EventType.BAND,
        status: EventStatus = EventStatus.SCHEDULED,
        bandId: String = "band_test",
        replacedEventId: String? = null,
    ): FestivalBand = FestivalBand(
        id = id,
        name = name,
        stage = stage,
        startTime = start?.let { LocalDateTime.parse(it) },
        endTime = end?.let { LocalDateTime.parse(it) },
        dayDate = dayDate,
        type = type,
        genre = "Metal",
        bandId = bandId,
        status = status,
        replacedEventId = replacedEventId,
    )

    // 1. Geänderte Auftrittszeit: alten Alarm stornieren & neuen einplanen + korrekter Hinweis
    @Test
    fun test01_timeShift_cancelsOldAndSchedulesNewWithImpactNotice() {
        val clock = fixedClock("2027-07-08T12:00:00")
        val delegate = RecordingAlarmDelegate()
        val storage = InMemoryAlarmSyncStorage()
        val reconciler = DynamicAlarmReconciler(delegate, storage, clock)

        val bandV1 = makeBand("evt_rhz_2027_band_1", "Arch Enemy", "Rock Stage", "2027-07-08T18:00:00", "2027-07-08T19:00:00")
        val res1 = reconciler.reconcile(
            activeYear = 2027,
            isActiveYearArchived = false,
            allBandsInActiveYear = listOf(bandV1),
            favoriteEventIds = setOf(bandV1.id),
            reminderMinutes = 10,
            packageSequence = 1,
        )
        assertTrue(res1.success)
        assertEquals(1, res1.scheduledCount)
        assertEquals(1, delegate.activeAlarms.size)

        delegate.resetCounters()
        val bandV2 = bandV1.copy(
            startTime = LocalDateTime.parse("2027-07-08T20:30:00"),
            endTime = LocalDateTime.parse("2027-07-08T21:30:00"),
            status = EventStatus.SHIFTED,
        )
        val res2 = reconciler.reconcile(
            activeYear = 2027,
            isActiveYearArchived = false,
            allBandsInActiveYear = listOf(bandV2),
            favoriteEventIds = setOf(bandV2.id),
            reminderMinutes = 10,
            packageSequence = 2,
        )
        assertTrue(res2.success)
        assertEquals(1, res2.updatedCount)
        assertTrue(delegate.cancelledEventIds.contains(bandV1.id))
        assertEquals(1, delegate.scheduledCalls.size)
        assertEquals(LocalDateTime.parse("2027-07-08T20:30:00"), delegate.activeAlarms[bandV2.id]?.first?.startTime)
        assertEquals(listOf(bandV2.id), res2.impactSummary.adjustedTimeOrDayEventIds)
        assertEquals("Erinnerung wurde an die neue Auftrittszeit angepasst.", res2.impactSummary.buildUserNotice())
    }

    // 2. Geänderter Auftrittstag verschiebt Erinnerung auf neuen Termin
    @Test
    fun test02_dayShift_movesReminderToNewDate() {
        val clock = fixedClock("2027-07-07T10:00:00")
        val delegate = RecordingAlarmDelegate()
        val storage = InMemoryAlarmSyncStorage()
        val reconciler = DynamicAlarmReconciler(delegate, storage, clock)

        val wedBand = makeBand("evt_day_shift", "Helloween", "Dark Stage", "2027-07-07T21:00:00", "2027-07-07T22:15:00", "2027-07-07")
        reconciler.reconcile(2027, false, listOf(wedBand), setOf(wedBand.id), 15, packageSequence = 1)
        val firstTrigger = storage.load().trackedAlarms[wedBand.id]!!.triggerEpochMilli

        val friBand = wedBand.copy(
            startTime = LocalDateTime.parse("2027-07-09T21:00:00"),
            endTime = LocalDateTime.parse("2027-07-09T22:15:00"),
            dayDate = "2027-07-09",
            status = EventStatus.SHIFTED,
        )
        val res2 = reconciler.reconcile(2027, false, listOf(friBand), setOf(friBand.id), 15, packageSequence = 2)
        val secondTrigger = storage.load().trackedAlarms[friBand.id]!!.triggerEpochMilli

        assertTrue(res2.success)
        assertEquals(1, res2.updatedCount)
        assertEquals(48L * 60L * 60L * 1000L, secondTrigger - firstTrigger)
    }

    // 3. Geänderte Bühne aktualisiert Benachrichtigungstext / getrackte Bühne
    @Test
    fun test03_stageChange_updatesAlarmStageAndNotificationText() {
        val clock = fixedClock("2027-07-08T12:00:00")
        val delegate = RecordingAlarmDelegate()
        val storage = InMemoryAlarmSyncStorage()
        val reconciler = DynamicAlarmReconciler(delegate, storage, clock)

        val bandV1 = makeBand("evt_stage_1", "Kreator", "Rock Stage", "2027-07-08T19:00:00", "2027-07-08T20:00:00")
        reconciler.reconcile(2027, false, listOf(bandV1), setOf(bandV1.id), 5, packageSequence = 1)
        delegate.resetCounters()

        val bandV2 = bandV1.copy(stage = "Dark Stage")
        val res2 = reconciler.reconcile(2027, false, listOf(bandV2), setOf(bandV2.id), 5, packageSequence = 2)

        assertTrue(res2.success)
        assertEquals(1, res2.updatedCount)
        assertEquals("Dark Stage", storage.load().trackedAlarms[bandV2.id]?.stage)
        assertEquals("Dark Stage", delegate.activeAlarms[bandV2.id]?.first?.stage)
        assertEquals(listOf(bandV2.id), res2.impactSummary.adjustedStageEventIds)
        assertEquals("Erinnerung wurde an die neue Bühne angepasst.", res2.impactSummary.buildUserNotice())
    }

    // 4. Bestätigte Absage + Ersatzband: Alarm stornieren, Favorit erhalten, Ersatzband OHNE Favorit/Alarm
    @Test
    fun test04_confirmedCancellation_cancelsAlarmKeepsFavoriteAndIgnoresReplacement() {
        val clock = fixedClock("2027-07-08T12:00:00")
        val delegate = RecordingAlarmDelegate()
        val storage = InMemoryAlarmSyncStorage()
        val reconciler = DynamicAlarmReconciler(delegate, storage, clock)

        val gutalax = makeBand("evt_gutalax", "Gutalax", "Rock Stage", "2027-07-08T16:00:00", "2027-07-08T16:45:00", bandId = "band_gutalax")
        val favorites = setOf(gutalax.id)
        reconciler.reconcile(2027, false, listOf(gutalax), favorites, 10, packageSequence = 1)
        assertEquals(1, delegate.activeAlarms.size)

        delegate.resetCounters()
        val gutalaxCancelled = gutalax.copy(status = EventStatus.CANCELLED)
        val replacement = makeBand(
            id = "evt_replacement_sodom",
            name = "Sodom",
            stage = "Rock Stage",
            start = "2027-07-08T16:00:00",
            end = "2027-07-08T16:45:00",
            bandId = "band_sodom",
            replacedEventId = gutalax.id,
        )

        val res2 = reconciler.reconcile(
            activeYear = 2027,
            isActiveYearArchived = false,
            allBandsInActiveYear = listOf(gutalaxCancelled, replacement),
            favoriteEventIds = favorites, // Favorit bleibt auf abgesagter Band!
            reminderMinutes = 10,
            packageSequence = 2,
        )

        assertTrue(res2.success)
        assertEquals(0, delegate.activeAlarms.size)
        assertTrue(delegate.cancelledEventIds.contains(gutalax.id))
        assertFalse(delegate.activeAlarms.containsKey(replacement.id))
        assertTrue("Favoritenmarkierung der abgesagten Band muss unverändert bleiben", gutalax.id in favorites)
        assertEquals(listOf(gutalax.id), res2.impactSummary.cancelledForBandCancellationEventIds)
        assertEquals("Erinnerung wegen Bandabsage deaktiviert.", res2.impactSummary.buildUserNotice())
    }

    // 5. Erstmals terminierter favorisierter Auftritt + Autogrammstunden
    @Test
    fun test05_firstTimeScheduledFavoriteAndSigningSessions() {
        val clock = fixedClock("2027-07-08T12:00:00")
        val delegate = RecordingAlarmDelegate()
        val storage = InMemoryAlarmSyncStorage()
        val reconciler = DynamicAlarmReconciler(delegate, storage, clock)

        val unscheduledBand = makeBand("evt_tba_1", "Blind Guardian", "Bühne folgt", start = null, end = null, dayDate = null, status = EventStatus.ANNOUNCED)
        val res1 = reconciler.reconcile(2027, false, listOf(unscheduledBand), setOf(unscheduledBand.id), 15, packageSequence = 1)
        assertTrue(res1.success)
        assertEquals(0, res1.scheduledCount)
        assertTrue(delegate.activeAlarms.isEmpty())

        // Jetzt erstmals terminiert + neue Autogrammstunde favorisiert
        val scheduledBand = unscheduledBand.copy(
            stage = "Dark Stage",
            startTime = LocalDateTime.parse("2027-07-08T22:00:00"),
            endTime = LocalDateTime.parse("2027-07-08T23:15:00"),
            dayDate = "2027-07-08",
            status = EventStatus.SCHEDULED,
        )
        val signing = makeBand(
            id = "evt_signing_bg",
            name = "Blind Guardian (Signing)",
            stage = "Signing Area",
            start = "2027-07-08T17:00:00",
            end = "2027-07-08T17:30:00",
            type = EventType.SIGNING,
        )
        val res2 = reconciler.reconcile(
            activeYear = 2027,
            isActiveYearArchived = false,
            allBandsInActiveYear = listOf(scheduledBand, signing),
            favoriteEventIds = setOf(scheduledBand.id, signing.id),
            reminderMinutes = 15,
            packageSequence = 2,
        )
        assertTrue(res2.success)
        assertEquals(2, res2.scheduledCount)
        assertTrue(delegate.activeAlarms.containsKey(scheduledBand.id))
        assertTrue(delegate.activeAlarms.containsKey(signing.id))
        assertTrue(storage.load().trackedAlarms[signing.id]!!.isSigning)

        // Signing verschoben -> Alarm nachführen
        delegate.resetCounters()
        val shiftedSigning = signing.copy(
            startTime = LocalDateTime.parse("2027-07-08T17:45:00"),
            endTime = LocalDateTime.parse("2027-07-08T18:15:00"),
            status = EventStatus.SHIFTED,
        )
        val res3 = reconciler.reconcile(
            activeYear = 2027,
            isActiveYearArchived = false,
            allBandsInActiveYear = listOf(scheduledBand, shiftedSigning),
            favoriteEventIds = setOf(scheduledBand.id, shiftedSigning.id),
            reminderMinutes = 15,
            packageSequence = 3,
        )
        assertTrue(res3.success)
        assertEquals(1, res3.updatedCount)
        assertEquals(1, res3.unchangedCount)
        assertEquals(1, delegate.scheduledCalls.size)
        assertEquals(shiftedSigning.id, delegate.scheduledCalls.first().first.id)
    }

    // 6. Entfernte Favoriten, geänderte Vorlaufzeit, Wecker deaktiviert (-1) & Idempotenz
    @Test
    fun test06_removedFavoritesLeadTimeChangeRemindersOffAndIdempotency() {
        val clock = fixedClock("2027-07-08T12:00:00")
        val delegate = RecordingAlarmDelegate()
        val storage = InMemoryAlarmSyncStorage()
        val reconciler = DynamicAlarmReconciler(delegate, storage, clock)

        val b1 = makeBand("evt_1", "Band A", start = "2027-07-08T16:00:00", end = "2027-07-08T17:00:00")
        val b2 = makeBand("evt_2", "Band B", start = "2027-07-08T18:00:00", end = "2027-07-08T19:00:00")
        reconciler.reconcile(2027, false, listOf(b1, b2), setOf(b1.id, b2.id), 5)
        assertEquals(2, delegate.activeAlarms.size)

        // Idempotenzprüfung: identischer Abgleich erzeugt NULL neue AlarmManager-Aufrufe!
        delegate.resetCounters()
        val idempotentRes = reconciler.reconcile(2027, false, listOf(b1, b2), setOf(b1.id, b2.id), 5)
        assertTrue(idempotentRes.success)
        assertEquals(0, idempotentRes.scheduledCount)
        assertEquals(0, idempotentRes.updatedCount)
        assertEquals(0, idempotentRes.cancelledCount)
        assertEquals(2, idempotentRes.unchangedCount)
        assertTrue(delegate.scheduledCalls.isEmpty())
        assertTrue(delegate.cancelledEventIds.isEmpty())

        // Favorit b1 entfernen -> nur b1 stornieren, b2 unverändert
        delegate.resetCounters()
        val removeRes = reconciler.reconcile(2027, false, listOf(b1, b2), setOf(b2.id), 5)
        assertTrue(removeRes.success)
        assertEquals(1, removeRes.cancelledCount)
        assertEquals(1, removeRes.unchangedCount)
        assertEquals(listOf(b1.id), delegate.cancelledEventIds)
        assertTrue(delegate.scheduledCalls.isEmpty())
        assertEquals(setOf(b2.id), delegate.activeAlarms.keys)

        // Vorlaufzeit von 5 auf 30 Min ändern -> b2 neu planen
        delegate.resetCounters()
        val leadRes = reconciler.reconcile(2027, false, listOf(b1, b2), setOf(b2.id), 30)
        assertTrue(leadRes.success)
        assertEquals(1, leadRes.updatedCount)
        assertEquals(30, delegate.activeAlarms[b2.id]?.second)

        // Wecker ausschalten (-1) -> keine neuen Alarme, bestehende gezielt stornieren
        delegate.resetCounters()
        val offRes = reconciler.reconcile(2027, false, listOf(b1, b2), setOf(b2.id), -1)
        assertTrue(offRes.success)
        assertTrue(delegate.activeAlarms.isEmpty())
        assertTrue(delegate.scheduledCalls.isEmpty())
        assertTrue(delegate.cancelledEventIds.contains(b2.id))
        assertTrue(storage.load().trackedAlarms.isEmpty())
    }

    // 7. Zeit- & Jahreslogik: Europe/Berlin, 06:00-Grenze, Nach-Mitternacht, Vergangenheit, verstrichene Vorlaufzeit, Archivjahr
    @Test
    fun test07_timeAndYearRules_midnightPastElapsedLeadAndArchivedYears() {
        // 08.07.2027 23:55 Uhr Europe/Berlin (+02:00)
        val clock = fixedClock("2027-07-08T23:55:00")
        val delegate = RecordingAlarmDelegate()
        val storage = InMemoryAlarmSyncStorage()
        val reconciler = DynamicAlarmReconciler(delegate, storage, clock)

        // Nach-Mitternacht-Slot (00:30 Uhr am 09.07. -> gehört noch zum Festivaltag 08.07. vor 06:00-Grenze)
        val afterMidnight = makeBand("evt_midnight", "Nightwish", start = "2027-07-09T00:30:00", end = "2027-07-09T01:45:00", dayDate = "2027-07-08")
        // Vorlaufzeit bereits verstrichen (Start 00:05 Uhr, 15 Min Vorlauf = 23:50 Uhr < 23:55 Uhr) -> keine verspätete Flut!
        val elapsedLead = makeBand("evt_elapsed_lead", "Elapsed", start = "2027-07-09T00:05:00", end = "2027-07-09T01:00:00", dayDate = "2027-07-08")
        // Bereits vergangenes Event
        val pastEvent = makeBand("evt_past", "Past", start = "2027-07-08T15:00:00", end = "2027-07-08T16:00:00", dayDate = "2027-07-08")

        val res = reconciler.reconcile(
            activeYear = 2027,
            isActiveYearArchived = false,
            allBandsInActiveYear = listOf(afterMidnight, elapsedLead, pastEvent),
            favoriteEventIds = setOf(afterMidnight.id, elapsedLead.id, pastEvent.id),
            reminderMinutes = 15,
        )
        assertTrue(res.success)
        assertEquals(setOf(afterMidnight.id), delegate.activeAlarms.keys)
        val expectedTrigger = LocalDateTime.parse("2027-07-09T00:15:00").atZone(FESTIVAL_ZONE).toInstant().toEpochMilli()
        assertEquals(expectedTrigger, storage.load().trackedAlarms[afterMidnight.id]?.triggerEpochMilli)

        // Archiviertes Jahr darf NIEMALS Alarme planen und muss ggf. alte Alarme stornieren
        delegate.resetCounters()
        val archivedRes = reconciler.reconcile(
            activeYear = 2026,
            isActiveYearArchived = true,
            allBandsInActiveYear = listOf(afterMidnight),
            favoriteEventIds = setOf(afterMidnight.id),
            reminderMinutes = 15,
        )
        assertTrue(archivedRes.success)
        assertTrue(delegate.activeAlarms.isEmpty())
        assertTrue(delegate.scheduledCalls.isEmpty())

        // Aktives Alarmjahr aus Jahresliste auflösen (ignoriert Archivjahre)
        val y2025 = FestivalYearData(
            festivalId = "rhz-2025",
            year = 2025,
            name = "ROCKHARZ 2025",
            startDate = "2025-07-02",
            endDate = "2025-07-05",
            programStatus = ProgramStatus.ARCHIVED,
        )
        val y2026 = FestivalYearData(
            festivalId = "rhz-2026",
            year = 2026,
            name = "ROCKHARZ 2026",
            startDate = "2026-07-01",
            endDate = "2026-07-04",
            programStatus = ProgramStatus.ARCHIVED,
        )
        val y2027 = FestivalYearData(
            festivalId = "rhz-2027",
            year = 2027,
            name = "ROCKHARZ 2027",
            startDate = "2027-07-07",
            endDate = "2027-07-10",
            programStatus = ProgramStatus.FULL_RUNNING_ORDER,
        )
        assertEquals(2027, FestivalRepositoryManager.resolveActiveAlarmYear(listOf(y2025, y2026, y2027), clock))
        assertNull(FestivalRepositoryManager.resolveActiveAlarmYear(listOf(y2025, y2026), clock))
    }

    // 8. Fehlende Benachrichtigungsberechtigung: keine neuen Alarme, bestehende sauber stornieren
    @Test
    fun test08_missingNotificationPermission_preventsSchedulingAndCancelsActive() {
        val clock = fixedClock("2027-07-08T12:00:00")
        val delegate = RecordingAlarmDelegate()
        val storage = InMemoryAlarmSyncStorage()
        val reconciler = DynamicAlarmReconciler(delegate, storage, clock)

        val b1 = makeBand("evt_perm", "Test", start = "2027-07-08T18:00:00", end = "2027-07-08T19:00:00")
        reconciler.reconcile(2027, false, listOf(b1), setOf(b1.id), 10, isNotificationPermitted = true)
        assertEquals(1, delegate.activeAlarms.size)

        delegate.resetCounters()
        val blockedRes = reconciler.reconcile(2027, false, listOf(b1), setOf(b1.id), 10, isNotificationPermitted = false)
        assertTrue(blockedRes.success)
        assertTrue(delegate.activeAlarms.isEmpty())
        assertTrue(delegate.scheduledCalls.isEmpty())
        assertTrue(delegate.cancelledEventIds.contains(b1.id))
    }

    // 9. Fehlgeschlagener Alarmabgleich markiert pendingSyncTargetKey dauerhaft und lässt sich nach Neustart fortsetzen
    @Test
    fun test09_failedAlarmSync_persistsPendingFlagAndResumesCleanly() {
        val clock = fixedClock("2027-07-08T12:00:00")
        val delegate = RecordingAlarmDelegate(failEventIds = setOf("evt_fail_2"))
        val storage = InMemoryAlarmSyncStorage()
        val reconciler = DynamicAlarmReconciler(delegate, storage, clock)

        val b1 = makeBand("evt_ok_1", "Band OK", start = "2027-07-08T17:00:00", end = "2027-07-08T18:00:00")
        val b2 = makeBand("evt_fail_2", "Band Fail", start = "2027-07-08T19:00:00", end = "2027-07-08T20:00:00")

        val failedRes = reconciler.reconcile(
            activeYear = 2027,
            isActiveYearArchived = false,
            allBandsInActiveYear = listOf(b1, b2),
            favoriteEventIds = setOf(b1.id, b2.id),
            reminderMinutes = 10,
            packageSequence = 2,
            targetKey = "year=2027|seq=2",
        )

        assertFalse(failedRes.success)
        assertEquals(listOf(b2.id), failedRes.failedEventIds)
        assertEquals("Erinnerungen konnten noch nicht vollständig aktualisiert werden.", failedRes.errorMessage)
        assertTrue("Ausstehender Abgleich muss dauerhaft markiert bleiben", storage.load().hasPendingSync)
        assertEquals("year=2027|seq=2", storage.load().pendingSyncTargetKey)
        assertEquals(1, delegate.activeAlarms.size) // b1 wurde trotzdem eingeplant

        // Neustart / Fehler behoben -> Fortsetzung komplettiert Abgleich
        delegate.failEventIds = emptySet()
        val resumedReconciler = DynamicAlarmReconciler(delegate, storage, clock)
        val resumedRes = resumedReconciler.reconcile(
            activeYear = 2027,
            isActiveYearArchived = false,
            allBandsInActiveYear = listOf(b1, b2),
            favoriteEventIds = setOf(b1.id, b2.id),
            reminderMinutes = 10,
            packageSequence = 2,
            targetKey = "year=2027|seq=2",
        )
        assertTrue(resumedRes.success)
        assertFalse(storage.load().hasPendingSync)
        assertEquals("year=2027|seq=2", storage.load().lastSyncedTargetKey)
        assertEquals(2, delegate.activeAlarms.size)
    }

    // 10. NotificationDeliveryValidator: Live-Prüfung gegen aktives Paket verhindert veraltete/abgesagte Benachrichtigungen
    @Test
    fun test10_notificationDeliveryValidator_suppressesStaleCancelledUnfavoritedAndUpdatesStage() {
        val nowMillis = fixedClock("2027-07-08T17:50:00").millis()
        val liveBand = makeBand("evt_live_1", "Arch Enemy", "Dark Stage", "2027-07-08T18:00:00", "2027-07-08T19:00:00")
        val liveStartMillis = liveBand.startTime!!.atZone(FESTIVAL_ZONE).toInstant().toEpochMilli()
        val liveEndMillis = liveBand.endTime!!.atZone(FESTIVAL_ZONE).toInstant().toEpochMilli()

        // Gültiger Live-Alarm -> zustellen mit aktuellem Bühnenname
        val allow = NotificationDeliveryValidator.evaluate(
            eventId = liveBand.id,
            intentStartEpochMilli = liveStartMillis,
            intentEndEpochMilli = liveEndMillis,
            activeBandsInActiveYear = listOf(liveBand),
            favoriteEventIdsInActiveYear = setOf(liveBand.id),
            isActiveYearArchived = false,
            reminderMinutes = 10,
            isNotificationPermitted = true,
            nowEpochMilli = nowMillis,
        )
        assertTrue(allow is NotificationDeliveryDecision.Deliver)
        assertTrue((allow as NotificationDeliveryDecision.Deliver).content.contains("Dark Stage"))

        // Veralteter PendingIntent nach Zeitverschiebung -> strikt unterdrücken!
        val staleTime = NotificationDeliveryValidator.evaluate(
            eventId = liveBand.id,
            intentStartEpochMilli = liveStartMillis - 60L * 60L * 1000L,
            intentEndEpochMilli = liveEndMillis - 60L * 60L * 1000L,
            activeBandsInActiveYear = listOf(liveBand),
            favoriteEventIdsInActiveYear = setOf(liveBand.id),
            isActiveYearArchived = false,
            reminderMinutes = 10,
            isNotificationPermitted = true,
            nowEpochMilli = nowMillis,
        )
        assertTrue(staleTime is NotificationDeliveryDecision.Suppress)

        // Abgesagte Band -> strikt unterdrücken!
        val cancelled = NotificationDeliveryValidator.evaluate(
            eventId = liveBand.id,
            intentStartEpochMilli = liveStartMillis,
            intentEndEpochMilli = liveEndMillis,
            activeBandsInActiveYear = listOf(liveBand.copy(status = EventStatus.CANCELLED)),
            favoriteEventIdsInActiveYear = setOf(liveBand.id),
            isActiveYearArchived = false,
            reminderMinutes = 10,
            isNotificationPermitted = true,
            nowEpochMilli = nowMillis,
        )
        assertTrue(cancelled is NotificationDeliveryDecision.Suppress)

        // Favorit entfernt -> strikt unterdrücken!
        val unfavorited = NotificationDeliveryValidator.evaluate(
            eventId = liveBand.id,
            intentStartEpochMilli = liveStartMillis,
            intentEndEpochMilli = liveEndMillis,
            activeBandsInActiveYear = listOf(liveBand),
            favoriteEventIdsInActiveYear = emptySet(),
            isActiveYearArchived = false,
            reminderMinutes = 10,
            isNotificationPermitted = true,
            nowEpochMilli = nowMillis,
        )
        assertTrue(unfavorited is NotificationDeliveryDecision.Suppress)

        // Wecker ausgeschaltet (-1) -> strikt unterdrücken!
        val remindersOff = NotificationDeliveryValidator.evaluate(
            eventId = liveBand.id,
            intentStartEpochMilli = liveStartMillis,
            intentEndEpochMilli = liveEndMillis,
            activeBandsInActiveYear = listOf(liveBand),
            favoriteEventIdsInActiveYear = setOf(liveBand.id),
            isActiveYearArchived = false,
            reminderMinutes = -1,
            isNotificationPermitted = true,
            nowEpochMilli = nowMillis,
        )
        assertTrue(remindersOff is NotificationDeliveryDecision.Suppress)

        // Event bereits beendet -> strikt unterdrücken!
        val afterEndMillis = fixedClock("2027-07-08T19:05:00").millis()
        val expired = NotificationDeliveryValidator.evaluate(
            eventId = liveBand.id,
            intentStartEpochMilli = liveStartMillis,
            intentEndEpochMilli = liveEndMillis,
            activeBandsInActiveYear = listOf(liveBand),
            favoriteEventIdsInActiveYear = setOf(liveBand.id),
            isActiveYearArchived = false,
            reminderMinutes = 10,
            isNotificationPermitted = true,
            nowEpochMilli = afterEndMillis,
        )
        assertTrue(expired is NotificationDeliveryDecision.Suppress)
    }

    // 11. BootReceiver unterstützt alle 5 Systemereignisse (Boot, App-Update, Zeit, Zeitzone, Exakte-Alarme)
    @Test
    fun test11_bootReceiver_supportsAllRequiredSystemActions() {
        assertTrue(BootReceiver.isSupportedAction("android.intent.action.BOOT_COMPLETED"))
        assertTrue(BootReceiver.isSupportedAction("android.intent.action.MY_PACKAGE_REPLACED"))
        assertTrue(BootReceiver.isSupportedAction("android.intent.action.TIME_SET"))
        assertTrue(BootReceiver.isSupportedAction("android.intent.action.TIMEZONE_CHANGED"))
        assertTrue(BootReceiver.isSupportedAction(BootReceiver.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED))
        assertFalse(BootReceiver.isSupportedAction("android.intent.action.AIRPLANE_MODE"))
        assertFalse(BootReceiver.isSupportedAction(null))
    }

    // 12. Phase-08A-Nachbesserung im LocalPackageStore: Schreibfehler bei security_floor.json nach active_state.json
    //     darf das aktivierte Paket NICHT löschen oder falsch als fehlgeschlagen melden und rekonstruiert Floor beim Neustart!
    @Test
    fun test12_localPackageStore_securityFloorFailureAfterPointerCommitIsConsistentAndRecoversOnRestart() {
        val feedRoot = resolveProjectFile("src/archiveTest/resources/online_test_feed")
        assertTrue("online_test_feed muss existieren", feedRoot.isDirectory)

        val priv = Ed25519PrivateKeyParameters(SecureRandom())
        val pubB64 = Base64.getEncoder().encodeToString(priv.generatePublicKey().encoded)
        val trustedKeys = listOf(
            TrustedSigningKey("rhz-phase09-test-k1", pubB64, "archive_test", KeyStatus.ACTIVE)
        )

        val v2Dir = File(feedRoot, "v2_update_available")
        val v2Files = loadDirectoryBytes(v2Dir)
        val (idxBytes, sigText, fileMap) = signFileMap(v2Files, priv, "rhz-phase09-test-k1", "archive_test", sequence = 2)

        val verified = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = idxBytes,
            signatureText = sigText,
            fileBytesMap = fileMap,
            trustedKeys = trustedKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 1,
        )
        assertTrue(verified is VerifiedOnlinePackageResult.Valid)
        val validV2 = verified as VerifiedOnlinePackageResult.Valid

        val storeDir = tempFolder.newFolder("phase09_floor_crash_store")
        val store = LocalPackageStore(storeDir, trustedKeys = trustedKeys, expectedChannel = "archive_test")

        val activation = store.stageAndActivate(
            verified = validV2,
            activatedAtUtc = "2027-05-01T12:00:00Z",
            onBeforeSecurityFloorWrite = { throw IOException("Simulierter Stromausfall vor security_floor.json") },
        )

        // Paket wurde bereits atomar über active_state.json aktiviert -> darf NICHT als Failed oder gelöscht enden!
        assertTrue("Bereits aktiviertes Paket muss als Activated gemeldet werden", activation is LocalActivationResult.Activated)
        val activated = activation as LocalActivationResult.Activated
        assertFalse(activated.securityFloorPersisted)
        assertNotNull(activated.securityFloorWarning)
        assertTrue("Ausstehender Alarmabgleich muss dauerhaft markiert sein", activated.state.alarmSyncPending)
        assertTrue("Aktiviertes Paketverzeichnis darf nicht gelöscht worden sein", File(File(storeDir, "packages"), activated.state.activeDirName).isDirectory)

        // Simulierter Neustart: loadActiveOrFallbackPackage() lädt Paket #2 UND rekonstruiert security_floor.json!
        val restartedStore = LocalPackageStore(storeDir, trustedKeys = trustedKeys, expectedChannel = "archive_test")
        val loaded = restartedStore.loadActiveOrFallbackPackage()
        assertNotNull(loaded)
        assertEquals(2, loaded!!.index.packageSequence)
        assertTrue("Nach Neustart vor Abschluss muss alarmSyncPending weiterhin true sein", loaded.alarmSyncPending)

        val reconstructedFloor = restartedStore.readSecurityFloor()
        assertEquals("Sicherheitsboden muss auf Paket #2 rekonstruiert sein", 2, reconstructedFloor.highestAcceptedSequence)
        assertTrue(File(storeDir, "security_floor.json").exists())

        // Abschluss des Alarmabgleichs quittieren
        assertTrue(
            restartedStore.markAlarmSyncResult(
                targetKey = loaded.alarmSyncTargetKey!!,
                success = true,
                completedAtUtc = "2027-05-01T12:00:05Z",
            )
        )
        val afterSync = restartedStore.loadActiveOrFallbackPackage()
        assertNotNull(afterSync)
        assertFalse(afterSync!!.alarmSyncPending)
    }

    // 13. Abbruch VOR Pointer-Commit lässt bestehenden Datenstand unberührt
    @Test
    fun test13_localPackageStore_crashBeforePointerCommitLeavesPreviousStateIntact() {
        val feedRoot = resolveProjectFile("src/archiveTest/resources/online_test_feed")
        val priv = Ed25519PrivateKeyParameters(SecureRandom())
        val pubB64 = Base64.getEncoder().encodeToString(priv.generatePublicKey().encoded)
        val trustedKeys = listOf(TrustedSigningKey("rhz-phase09-test-k2", pubB64, "archive_test", KeyStatus.ACTIVE))

        val v2Files = loadDirectoryBytes(File(feedRoot, "v2_update_available"))
        val (idxBytes, sigText, fileMap) = signFileMap(v2Files, priv, "rhz-phase09-test-k2", "archive_test", sequence = 2)
        val validV2 = OnlinePackageVerifier.verifyCompletePackage(idxBytes, sigText, fileMap, trustedKeys, "archive_test", 1) as VerifiedOnlinePackageResult.Valid

        val storeDir = tempFolder.newFolder("phase09_pre_commit_crash")
        val store = LocalPackageStore(storeDir, trustedKeys = trustedKeys, expectedChannel = "archive_test")
        val failed = store.stageAndActivate(
            verified = validV2,
            activatedAtUtc = "2027-05-01T12:00:00Z",
            onBeforePointerCommit = { throw IOException("Abbruch vor Pointer-Commit") },
        )
        assertTrue(failed is LocalActivationResult.Failed)
        assertNull(store.readActiveState())
        assertEquals(1, store.readSecurityFloor().highestAcceptedSequence)
    }

    // 14. Serialisierung zwischen schnellen Favoritenänderungen und exklusivem Update-/Alarmblock ohne Deadlock
    @Test
    fun test14_favoriteSaveCoordinator_serializesRapidSavesWithExclusiveUpdateAndAlarmSync() = runBlocking {
        val eventLog = CopyOnWriteArrayList<String>()
        val persistedByYear = mutableMapOf<Int, Set<String>>()
        val coordinator = FavoriteSaveCoordinator(
            scope = this,
            prefs = InMemorySharedPrefs(),
            ioDispatcher = Dispatchers.Default,
            saveAction = { _, year, favs, _ ->
                Thread.sleep(10)
                persistedByYear[year] = favs.toSet()
                eventLog.add("save:${favs.sorted().joinToString(",")}")
                true
            },
            readPersistedAction = { _, year -> persistedByYear[year] ?: emptySet() },
            alarmReconciler = { _, _, _ ->
                eventLog.add("reconcile_fav")
            },
        )

        val b1 = makeBand("evt_a", "Band A")
        val b2 = makeBand("evt_b", "Band B")

        coordinator.enqueueSave(2027, setOf("evt_a"), setOf("evt_a", "evt_b"), listOf(b1, b2), false)
        val exclusiveJob = async {
            coordinator.runExclusiveWithFavorites {
                eventLog.add("update_start")
                delay(25)
                eventLog.add("update_alarm_reconcile")
                eventLog.add("update_end")
            }
        }
        coordinator.enqueueSave(2027, setOf("evt_a", "evt_b"), setOf("evt_a", "evt_b"), listOf(b1, b2), false)

        exclusiveJob.await()
        coordinator.awaitIdle()
        coordinator.close()

        assertEquals(setOf("evt_a", "evt_b"), persistedByYear[2027])
        val startIdx = eventLog.indexOf("update_start")
        val endIdx = eventLog.indexOf("update_end")
        assertTrue(startIdx >= 0 && endIdx > startIdx)
        // Keine Favoriten-Speicherung darf sich zwischen update_start und update_end drängen!
        val between = eventLog.subList(startIdx + 1, endIdx)
        assertEquals(listOf("update_alarm_reconcile"), between)
    }

    // 15. ChangeHistoryHelper erzeugt korrekte Phase-09-Alarmhinweise (nur aktives Jahr & aktiver Wecker)
    @Test
    fun test15_changeHistoryHelper_buildsAlarmNotesCorrectly() {
        val band = makeBand("evt_h1", "Arch Enemy", "Dark Stage", bandId = "band_arch_enemy")
        val entries = listOf(
            ChangeLogEntry("ch_time", "rhz-2027", 2, "2027-04-12T10:00:00Z", ChangeType.TIME_SHIFT, "band_arch_enemy", "evt_h1", "18:00", "20:00", null),
            ChangeLogEntry("ch_cancel", "rhz-2027", 2, "2027-04-12T09:00:00Z", ChangeType.BAND_CANCELLED, "band_arch_enemy", "evt_h1", "SCHEDULED", "CANCELLED", null),
            ChangeLogEntry("ch_rep", "rhz-2027", 2, "2027-04-12T08:00:00Z", ChangeType.REPLACEMENT_BAND, "band_sodom", "evt_rep", null, "Sodom", null),
        )

        val activeItems = ChangeHistoryHelper.buildHistoryForYear(
            selectedYear = 2027,
            activeChangelog = entries,
            bandsInYear = listOf(band),
            favoriteEventIdsInYear = setOf("evt_h1"),
            isArchivedYear = false,
            reminderMinutes = 10,
        )
        assertEquals("Erinnerung wurde an die neue Auftrittszeit angepasst.", activeItems.first { it.entry.changeId == "ch_time" }.alarmStatusNote)
        assertEquals("Erinnerung wegen Bandabsage deaktiviert.", activeItems.first { it.entry.changeId == "ch_cancel" }.alarmStatusNote)
        assertTrue(activeItems.first { it.entry.changeId == "ch_rep" }.alarmStatusNote!!.contains("keine automatische Favoriten"))

        // Im Archivjahr oder bei Wecker aus (-1) keine aktiven Alarm-Anpassungshinweise
        val archivedItems = ChangeHistoryHelper.buildHistoryForYear(
            selectedYear = 2027,
            activeChangelog = entries,
            bandsInYear = listOf(band),
            favoriteEventIdsInYear = setOf("evt_h1"),
            isArchivedYear = true,
            reminderMinutes = 10,
        )
        assertNull(archivedItems.first { it.entry.changeId == "ch_time" }.alarmStatusNote)

        val offItems = ChangeHistoryHelper.buildHistoryForYear(
            selectedYear = 2027,
            activeChangelog = entries,
            bandsInYear = listOf(band),
            favoriteEventIdsInYear = setOf("evt_h1"),
            isArchivedYear = false,
            reminderMinutes = -1,
        )
        assertNull(offItems.first { it.entry.changeId == "ch_time" }.alarmStatusNote)
    }

    // 16. Gezielte Stornierung berührt niemals historische Konflikt-IDs
    @Test
    fun test16_targetedCancellation_neverTouchesHistoricalConflictIds() {
        val clock = fixedClock("2027-07-08T12:00:00")
        val delegate = RecordingAlarmDelegate()
        val storage = InMemoryAlarmSyncStorage()
        val reconciler = DynamicAlarmReconciler(delegate, storage, clock)

        val band = makeBand("evt_normal_1", "Normal Band", start = "2027-07-08T18:00:00", end = "2027-07-08T19:00:00")
        reconciler.reconcile(2027, false, listOf(band), setOf(band.id), 5)
        delegate.resetCounters()
        reconciler.reconcile(2027, false, listOf(band), emptySet(), -1)

        assertTrue(delegate.cancelledEventIds.none { it in FavoritesMigrationHelper.HISTORICAL_CONFLICT_IDS })
    }

    // 17. Phase 09A: Verspätete Broadcasts älterer Generationen / verschobener Termine dürfen
    //     NIEMALS den inzwischen neu eingeplanten gültigen Alarm desselben Events stornieren!
    @Test
    fun test17_staleBroadcastFromEarlierGeneration_suppressedWithoutCancellingNewerValidAlarm() {
        val clock = fixedClock("2027-07-08T17:50:00")
        val shiftedBand = makeBand(
            id = "evt_shift_guard_1",
            name = "Arch Enemy",
            stage = "Dark Stage",
            start = "2027-07-08T20:00:00",
            end = "2027-07-08T21:00:00",
            status = EventStatus.SHIFTED,
        )
        val newStartMillis = shiftedBand.startTime!!.atZone(FESTIVAL_ZONE).toInstant().toEpochMilli()
        val newEndMillis = shiftedBand.endTime!!.atZone(FESTIVAL_ZONE).toInstant().toEpochMilli()
        val newTriggerMillis = newStartMillis - 10 * 60_000L

        val oldStartMillis = LocalDateTime.parse("2027-07-08T18:00:00").atZone(FESTIVAL_ZONE).toInstant().toEpochMilli()
        val oldEndMillis = LocalDateTime.parse("2027-07-08T19:00:00").atZone(FESTIVAL_ZONE).toInstant().toEpochMilli()
        val oldTriggerMillis = oldStartMillis - 10 * 60_000L

        val currentTrackedGen2 = ScheduledAlarmRecord(
            eventId = shiftedBand.id,
            year = 2027,
            bandName = shiftedBand.name,
            stage = shiftedBand.stage,
            isSigning = false,
            startEpochMilli = newStartMillis,
            endEpochMilli = newEndMillis,
            triggerEpochMilli = newTriggerMillis,
            minutesBefore = 10,
            isExact = true,
            packageSequence = 4,
            alarmGeneration = 2L,
        )

        // (a) Verspäteter Gen-1-Broadcast nach Zeitverschiebung -> unterdrücken, aber NICHT stornieren!
        val staleShifted = NotificationDeliveryValidator.evaluate(
            eventId = shiftedBand.id,
            intentStartEpochMilli = oldStartMillis,
            intentEndEpochMilli = oldEndMillis,
            activeBandsInActiveYear = listOf(shiftedBand),
            favoriteEventIdsInActiveYear = setOf(shiftedBand.id),
            isActiveYearArchived = false,
            reminderMinutes = 10,
            isNotificationPermitted = true,
            nowEpochMilli = clock.millis(),
            intentAlarmGeneration = 1L,
            intentTriggerEpochMilli = oldTriggerMillis,
            trackedAlarm = currentTrackedGen2,
        )
        assertTrue(staleShifted is NotificationDeliveryDecision.Suppress)
        assertFalse(
            "Verspäteter Gen-1-Broadcast darf den neuen Gen-2-Alarm NIEMALS stornieren!",
            (staleShifted as NotificationDeliveryDecision.Suppress).shouldCancelStaleIntent,
        )

        // (b) Verspäteter Gen-1-Broadcast nach reinem Bühnenwechsel (gleiche Zeit, alte Generation) -> unterdrücken, NICHT stornieren!
        val staleStageGen = NotificationDeliveryValidator.evaluate(
            eventId = shiftedBand.id,
            intentStartEpochMilli = newStartMillis,
            intentEndEpochMilli = newEndMillis,
            activeBandsInActiveYear = listOf(shiftedBand),
            favoriteEventIdsInActiveYear = setOf(shiftedBand.id),
            isActiveYearArchived = false,
            reminderMinutes = 10,
            isNotificationPermitted = true,
            nowEpochMilli = newTriggerMillis,
            intentAlarmGeneration = 1L,
            intentTriggerEpochMilli = newTriggerMillis,
            trackedAlarm = currentTrackedGen2,
        )
        assertTrue(staleStageGen is NotificationDeliveryDecision.Suppress)
        assertFalse((staleStageGen as NotificationDeliveryDecision.Suppress).shouldCancelStaleIntent)

        // (c) Verfrühter Broadcast nach Verkürzung der Vorlaufzeit (30 Min -> 10 Min) -> unterdrücken, NICHT stornieren!
        val staleLeadTime = NotificationDeliveryValidator.evaluate(
            eventId = shiftedBand.id,
            intentStartEpochMilli = newStartMillis,
            intentEndEpochMilli = newEndMillis,
            activeBandsInActiveYear = listOf(shiftedBand),
            favoriteEventIdsInActiveYear = setOf(shiftedBand.id),
            isActiveYearArchived = false,
            reminderMinutes = 10,
            isNotificationPermitted = true,
            nowEpochMilli = newStartMillis - 30 * 60_000L,
            intentAlarmGeneration = 1L,
            intentTriggerEpochMilli = newStartMillis - 30 * 60_000L,
            trackedAlarm = currentTrackedGen2,
        )
        assertTrue(staleLeadTime is NotificationDeliveryDecision.Suppress)
        assertFalse((staleLeadTime as NotificationDeliveryDecision.Suppress).shouldCancelStaleIntent)

        // (d) Passender Gen-2-Broadcast zum neuen Termin -> reguläre Zustellung mit neuer Bühne!
        val validGen2 = NotificationDeliveryValidator.evaluate(
            eventId = shiftedBand.id,
            intentStartEpochMilli = newStartMillis,
            intentEndEpochMilli = newEndMillis,
            activeBandsInActiveYear = listOf(shiftedBand),
            favoriteEventIdsInActiveYear = setOf(shiftedBand.id),
            isActiveYearArchived = false,
            reminderMinutes = 10,
            isNotificationPermitted = true,
            nowEpochMilli = newTriggerMillis,
            intentAlarmGeneration = 2L,
            intentTriggerEpochMilli = newTriggerMillis,
            trackedAlarm = currentTrackedGen2,
        )
        assertTrue(validGen2 is NotificationDeliveryDecision.Deliver)
        assertTrue((validGen2 as NotificationDeliveryDecision.Deliver).content.contains("Dark Stage"))

        // (e) Tatsächlich abgesagtes oder entfavorisiertes Event -> unterdrücken UND obsoleten Intent bereinigen
        val cancelledDecision = NotificationDeliveryValidator.evaluate(
            eventId = shiftedBand.id,
            intentStartEpochMilli = newStartMillis,
            intentEndEpochMilli = newEndMillis,
            activeBandsInActiveYear = listOf(shiftedBand.copy(status = EventStatus.CANCELLED)),
            favoriteEventIdsInActiveYear = setOf(shiftedBand.id),
            isActiveYearArchived = false,
            reminderMinutes = 10,
            isNotificationPermitted = true,
            nowEpochMilli = newTriggerMillis,
            intentAlarmGeneration = 2L,
            intentTriggerEpochMilli = newTriggerMillis,
            trackedAlarm = null,
        )
        assertTrue(cancelledDecision is NotificationDeliveryDecision.Suppress)
        assertTrue((cancelledDecision as NotificationDeliveryDecision.Suppress).shouldCancelStaleIntent)
    }

    // 18. Phase 09A: AlarmSyncStateCodec & DynamicAlarmReconciler halten Alarmgeneration strikt monoton
    @Test
    fun test18_alarmGeneration_incrementsOnChangesStaysStableOnIdempotentReconcileAndRoundTrips() {
        val clock = fixedClock("2027-07-08T12:00:00")
        val delegate = RecordingAlarmDelegate()
        val storage = InMemoryAlarmSyncStorage()
        val reconciler = DynamicAlarmReconciler(delegate, storage, clock)

        val bandV1 = makeBand("evt_gen_1", "Gen Band", stage = "Rock Stage", start = "2027-07-08T18:00:00", end = "2027-07-08T19:00:00")
        reconciler.reconcile(2027, false, listOf(bandV1), setOf(bandV1.id), 10)
        val gen1 = storage.load().trackedAlarms[bandV1.id]!!.alarmGeneration
        assertEquals(1L, gen1)

        // Idempotenter Wiederholungsabgleich -> Generation bleibt stabil (1L)
        reconciler.reconcile(2027, false, listOf(bandV1), setOf(bandV1.id), 10)
        assertEquals(1L, storage.load().trackedAlarms[bandV1.id]!!.alarmGeneration)

        // Zeitverschiebung -> neue Generation (2L)
        val bandV2 = bandV1.copy(
            startTime = LocalDateTime.parse("2027-07-08T20:00:00"),
            endTime = LocalDateTime.parse("2027-07-08T21:00:00"),
            status = EventStatus.SHIFTED,
        )
        reconciler.reconcile(2027, false, listOf(bandV2), setOf(bandV2.id), 10)
        val gen2 = storage.load().trackedAlarms[bandV2.id]!!.alarmGeneration
        assertTrue("Generation muss bei Umplanung steigen", gen2 > gen1)

        // JSON-Codec Roundtrip bewahrt alarmGeneration und nextAlarmGeneration
        val serialized = AlarmSyncStateCodec.serialize(storage.load())
        val restored = AlarmSyncStateCodec.deserialize(serialized)
        assertEquals(gen2, restored.trackedAlarms[bandV2.id]!!.alarmGeneration)
        assertTrue(restored.nextAlarmGeneration > gen2)
    }

    // 19. Phase 09A: Signiertes Testpaket #4 (v4_alarm_update) verifiziert strikt monoton nach #3,
    //     steuert Alarm-Verschiebung/-Absage, erzeugt ChangeHistory-Hinweise und lehnt Downgrade/Manipulation ab!
    @Test
    fun test19_signedArchiveTestPackageV4_verifiesMonotonicallyAfterV3AndDrivesAlarmImpact() {
        val feedRoot = resolveProjectFile("src/archiveTest/resources/online_test_feed")
        val v3Dir = File(feedRoot, "v3_key_rotation")
        val v4Dir = File(feedRoot, "v4_alarm_update")
        assertTrue("v3_key_rotation muss existieren", v3Dir.isDirectory)
        assertTrue("v4_alarm_update muss existieren", v4Dir.isDirectory)

        val trustedArchiveTestKeys = listOf(
            TrustedSigningKey("rhz-archivetest-ed25519-v1", "iZN5/Xv+oaY8krX9GxbiIRHhHbl8w9UNSBSjU9WEV0M=", "archive_test", KeyStatus.ACTIVE),
            TrustedSigningKey("rhz-archivetest-ed25519-v2", "z75ewwarT8/SieRyiycRSs1OL4TEtjZ/Paxe4XjEIz0=", "archive_test", KeyStatus.ACTIVE),
            TrustedSigningKey("rhz-archivetest-ed25519-v3", "FnFp9/KuyxW70aozKM45vNIsnxm9WzWhQcPcq6Qe3QE=", "archive_test", KeyStatus.ACTIVE),
        )

        fun verifyFeedDir(dir: File, minSeq: Int, floor: PackageSecurityFloor?): VerifiedOnlinePackageResult {
            val idxBytes = File(dir, "package_index.json").readBytes()
            val sigText = File(dir, "package_index.json.sig").readText(Charsets.UTF_8)
            val dataFiles = loadDirectoryBytes(dir)
            return OnlinePackageVerifier.verifyCompletePackage(
                indexBytes = idxBytes,
                signatureText = sigText,
                fileBytesMap = dataFiles,
                trustedKeys = trustedArchiveTestKeys,
                expectedChannel = "archive_test",
                minPackageSequence = minSeq,
                securityFloor = floor,
            )
        }

        fun toFestivalBands(pkg: PackageValidationResult.Success, year: Int): List<FestivalBand> {
            val bandsById = pkg.bands.associateBy { it.bandId }
            val events = pkg.yearDataList.first { it.first.year == year }.second
            return events.mapNotNull { evt ->
                val b = bandsById[evt.bandId] ?: return@mapNotNull null
                FestivalBand(
                    id = evt.eventId,
                    name = if (evt.type == EventType.SIGNING) "${b.name} (Signing)" else b.name,
                    stage = evt.stage ?: if (evt.type == EventType.SIGNING) "Signing Area" else "Bühne",
                    startTime = evt.startTime,
                    endTime = evt.endTime,
                    dayDate = evt.dayDate,
                    type = evt.type,
                    bandId = b.bandId,
                    status = evt.status,
                    replacedEventId = evt.replacedEventId,
                )
            }
        }

        val v3Verified = verifyFeedDir(v3Dir, minSeq = 1, floor = null)
        assertTrue("v3_key_rotation muss gültig sein: $v3Verified", v3Verified is VerifiedOnlinePackageResult.Valid)
        val v3Valid = v3Verified as VerifiedOnlinePackageResult.Valid
        assertEquals(3, v3Valid.index.packageSequence)

        val storeDir = tempFolder.newFolder("phase09a_v3_to_v4_store")
        val store = LocalPackageStore(storeDir, trustedKeys = trustedArchiveTestKeys, expectedChannel = "archive_test")
        assertTrue(store.stageAndActivate(v3Valid, "2027-04-20T15:00:00Z") is LocalActivationResult.Activated)
        val floorAfterV3 = store.readSecurityFloor()
        assertEquals(3, floorAfterV3.highestAcceptedSequence)
        assertEquals(3, floorAfterV3.highestAcceptedYearVersions[2027])

        // Paket #4 strikt monoton gegen Sicherheitsboden aus #3 verifizieren & aktivieren
        val v4Verified = verifyFeedDir(
            v4Dir,
            minSeq = floorAfterV3.highestAcceptedSequence + 1,
            floor = floorAfterV3,
        )
        assertTrue("v4_alarm_update muss gültig sein: $v4Verified", v4Verified is VerifiedOnlinePackageResult.Valid)
        val v4Valid = v4Verified as VerifiedOnlinePackageResult.Valid
        assertEquals(4, v4Valid.index.packageSequence)
        assertEquals(4, v4Valid.validatedPackage.manifest.years.first { it.year == 2027 }.dataVersion)

        // Alarmabgleich von v3 -> v4 für isolierte Test-Favoriten
        val clock = fixedClock("2027-07-08T12:00:00")
        val delegate = RecordingAlarmDelegate()
        val syncStorage = InMemoryAlarmSyncStorage()
        val reconciler = DynamicAlarmReconciler(delegate, syncStorage, clock)

        val favs = setOf(
            "evt_rhz_2027_band_blind_guardian_live_1",
            "evt_rhz_2027_band_blind_guardian_sig_1",
            "evt_rhz_2027_band_sodom_live_1",
        )
        val v3Bands = toFestivalBands(v3Valid.validatedPackage, 2027)
        val r3 = reconciler.reconcile(2027, false, v3Bands, favs, 10, packageSequence = 3, targetKey = "year=2027|seq=3")
        assertTrue(r3.success)
        assertEquals(3, r3.scheduledCount)

        assertTrue(store.stageAndActivate(v4Valid, "2027-04-25T16:05:00Z") is LocalActivationResult.Activated)
        assertEquals(4, store.readSecurityFloor().highestAcceptedSequence)
        assertEquals(4, store.readSecurityFloor().highestAcceptedYearVersions[2027])

        val v4Bands = toFestivalBands(v4Valid.validatedPackage, 2027)
        delegate.resetCounters()
        val r4 = reconciler.reconcile(2027, false, v4Bands, favs, 10, packageSequence = 4, targetKey = "year=2027|seq=4")
        assertTrue(r4.success)
        assertEquals(1, r4.updatedCount) // Blind Guardian live verschoben + Dark Stage
        assertEquals(1, r4.cancelledCount) // Blind Guardian Signing abgesagt
        assertEquals(1, r4.unchangedCount) // Sodom unverändert
        assertEquals(listOf("evt_rhz_2027_band_blind_guardian_live_1"), r4.impactSummary.adjustedTimeOrDayEventIds)
        assertEquals(listOf("evt_rhz_2027_band_blind_guardian_sig_1"), r4.impactSummary.cancelledForBandCancellationEventIds)

        // Änderungshistorie enthält die erwarteten Hinweise für v4
        val historyItems = ChangeHistoryHelper.buildHistoryForYear(
            selectedYear = 2027,
            activeChangelog = v4Valid.validatedPackage.changeLog,
            bandsInYear = v4Bands,
            favoriteEventIdsInYear = favs,
            isArchivedYear = false,
            reminderMinutes = 10,
        )
        val bgTime = historyItems.first { it.entry.changeId == "chg_test_2027_v4_time_shift_blind_guardian" }
        val bgStage = historyItems.first { it.entry.changeId == "chg_test_2027_v4_stage_shift_blind_guardian" }
        val bgSig = historyItems.first { it.entry.changeId == "chg_test_2027_v4_cancelled_signing_blind_guardian" }
        assertEquals("Erinnerung wurde an die neue Auftrittszeit angepasst.", bgTime.alarmStatusNote)
        assertEquals("Erinnerung wurde an die neue Bühne angepasst.", bgStage.alarmStatusNote)
        assertEquals("Erinnerung wegen Bandabsage deaktiviert.", bgSig.alarmStatusNote)

        // Downgrade zurück auf v3 und manipulierte v4-Kopie werden strikt abgelehnt
        val floorAfterV4 = store.readSecurityFloor()
        val downgradeAttempt = verifyFeedDir(
            v3Dir,
            minSeq = floorAfterV4.highestAcceptedSequence + 1,
            floor = floorAfterV4,
        )
        assertTrue("Downgrade auf #3 muss abgelehnt werden", downgradeAttempt is VerifiedOnlinePackageResult.Invalid)

        val tamperedFiles = loadDirectoryBytes(v4Dir).toMutableMap()
        tamperedFiles["changelog.json"] = (tamperedFiles.getValue("changelog.json").toString(Charsets.UTF_8) + " ").toByteArray(Charsets.UTF_8)
        val tamperedAttempt = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = File(v4Dir, "package_index.json").readBytes(),
            signatureText = File(v4Dir, "package_index.json.sig").readText(Charsets.UTF_8),
            fileBytesMap = tamperedFiles,
            trustedKeys = trustedArchiveTestKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 4,
        )
        assertTrue("Manipulierte Datei muss abgelehnt werden", tamperedAttempt is VerifiedOnlinePackageResult.Invalid)
    }

    private fun resolveProjectFile(relativeFromApp: String): File {
        val f1 = File(relativeFromApp)
        val f2 = File("app/$relativeFromApp")
        return if (f1.exists()) f1 else f2
    }

    private fun loadDirectoryBytes(dir: File): Map<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        dir.walkTopDown().filter { it.isFile }.forEach { f ->
            val rel = dir.toPath().relativize(f.toPath()).toString().replace("\\", "/")
            if (rel != "package_index.json" && rel != "package_index.json.sig") {
                map[rel] = f.readBytes()
            }
        }
        return map
    }

    private fun signFileMap(
        fileMap: Map<String, ByteArray>,
        priv: Ed25519PrivateKeyParameters,
        keyId: String,
        channel: String,
        sequence: Int,
        publishedAt: String = "2027-04-12T10:30:00Z",
    ): Triple<ByteArray, String, Map<String, ByteArray>> {
        val manifestObj = JSONObject(fileMap.getValue("manifest.json").toString(Charsets.UTF_8))
        val yearsArr = JSONArray()
        val manYears = manifestObj.getJSONArray("years")
        for (i in 0 until manYears.length()) {
            val y = manYears.getJSONObject(i)
            yearsArr.put(JSONObject().apply {
                put("festivalId", y.getString("festivalId"))
                put("year", y.getInt("year"))
                put("dataVersion", y.getInt("dataVersion"))
            })
        }
        val filesArr = JSONArray()
        for ((rel, bytes) in fileMap.toSortedMap()) {
            filesArr.put(JSONObject().apply {
                put("path", rel)
                put("sizeBytes", bytes.size)
                put("sha256", FestivalDataPackageValidator.computeSha256(bytes))
            })
        }
        val indexObj = JSONObject().apply {
            put("schemaVersion", 1)
            put("channel", channel)
            put("packageSequence", sequence)
            put("publishedAt", publishedAt)
            put("keyId", keyId)
            put("latestYear", manifestObj.getInt("latestYear"))
            put("years", yearsArr)
            put("files", filesArr)
        }
        val indexBytes = (indexObj.toString(2) + "\n").toByteArray(Charsets.UTF_8)
        val signer = Ed25519Signer()
        signer.init(true, priv)
        signer.update(indexBytes, 0, indexBytes.size)
        val sigText = Base64.getEncoder().encodeToString(signer.generateSignature()) + "\n"
        return Triple(indexBytes, sigText, fileMap)
    }

    private class InMemorySharedPrefs : android.content.SharedPreferences {
        private val data = mutableMapOf<String, Any?>()
        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? Set<String>)?.toMutableSet() ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun edit(): android.content.SharedPreferences.Editor = object : android.content.SharedPreferences.Editor {
            private val updates = mutableMapOf<String, Any?>()
            private val removals = mutableSetOf<String>()
            private var clearAll = false
            override fun putString(key: String?, value: String?) = apply { if (key != null) updates[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { if (key != null) updates[key] = values?.toSet() }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) updates[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) updates[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) updates[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) updates[key] = value }
            override fun remove(key: String?) = apply { if (key != null) removals.add(key) }
            override fun clear() = apply { clearAll = true }
            override fun commit(): Boolean {
                if (clearAll) data.clear()
                removals.forEach { data.remove(it) }
                data.putAll(updates)
                return true
            }
            override fun apply() { commit() }
        }
    }
}

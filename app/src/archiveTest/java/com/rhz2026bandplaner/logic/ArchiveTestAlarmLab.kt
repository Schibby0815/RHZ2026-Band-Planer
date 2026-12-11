package com.rhz2026bandplaner.logic

import android.content.Context
import com.rhz2026bandplaner.data.EventStatus
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalBand
import org.json.JSONArray
import org.json.JSONObject
import java.time.Clock
import java.time.Instant
import java.time.format.DateTimeFormatter

data class AlarmLabScenarioInfo(
    val id: String,
    val title: String,
    val description: String,
)

data class AlarmLabActionFeedback(
    val message: String,
    val reconciliationResult: AlarmReconciliationResult? = null,
)

/**
 * Isolierte, wiederholbare Alarm-Testumgebung exklusiv für `RHZ Archiv-Test` (`src/archiveTest`).
 *
 * - Speichert sämtliche Test-Events und Test-Favoriten in getrennten SharedPreferences
 *   (`rhz_archivetest_alarm_lab`) – bereits übernommene Online-Testpakete und echte
 *   Nutzerfavoriten in `rockharz_prefs` werden NIEMALS gelöscht oder überschrieben.
 * - Verwendet injizierbare [Clock] und kurze, real prüfbare Alarmzeiten über den echten
 *   Android-AlarmManager, [AlarmIdRegistry], [DynamicAlarmReconciler] und [NotificationReceiver].
 * - Gelangt durch Gradle-SourceSet-Trennung niemals in `debug` oder `release`.
 */
object ArchiveTestAlarmLab {

    const val isEnabled: Boolean = true

    private const val PREFS_NAME = "rhz_archivetest_alarm_lab"
    private const val KEY_EVENTS_JSON = "lab_events_json"
    private const val KEY_FAVORITES_SET = "lab_favorite_ids"
    private const val KEY_YEAR = "lab_target_year"

    const val EVENT_ID_BAND = "archivetest_alarm_band_1"
    const val EVENT_ID_SIGNING = "archivetest_alarm_signing_1"
    const val EVENT_ID_REPLACEMENT = "archivetest_alarm_replacement_1"
    const val EVENT_ID_UNSCHEDULED = "archivetest_alarm_unscheduled_1"

    const val SCENARIO_CREATE_SHORT_ALARMS = "create_short_alarms"
    const val SCENARIO_SHIFT_TIME = "shift_time"
    const val SCENARIO_CHANGE_STAGE = "change_stage"
    const val SCENARIO_CANCEL_WITH_REPLACEMENT = "cancel_with_replacement"
    const val SCENARIO_FIRST_TIME_SCHEDULE = "first_time_schedule"
    const val SCENARIO_CLEAR_LAB_EVENTS = "clear_lab_events"

    fun getScenarios(): List<AlarmLabScenarioInfo> = listOf(
        AlarmLabScenarioInfo(
            id = SCENARIO_CREATE_SHORT_ALARMS,
            title = "1. Kurz-Alarme anlegen (Band + Signing, Auslösung in ~45–60 Sek.)",
            description = "Erstellt je ein isoliertes Test-Konzert und eine Test-Autogrammstunde als Labor-Favoriten und plant echte Systemalarme ein.",
        ),
        AlarmLabScenarioInfo(
            id = SCENARIO_SHIFT_TIME,
            title = "2. Zeitverschiebung (+2 Min) simulieren",
            description = "Verschiebt das Test-Konzert um +2 Minuten: alter Alarm wird storniert, neuer Alarm eingeplant.",
        ),
        AlarmLabScenarioInfo(
            id = SCENARIO_CHANGE_STAGE,
            title = "3. Bühnenwechsel (Dark Stage ↔ Rock Stage)",
            description = "Ändert die Bühne des Test-Konzerts und aktualisiert den Benachrichtigungstext im PendingIntent.",
        ),
        AlarmLabScenarioInfo(
            id = SCENARIO_CANCEL_WITH_REPLACEMENT,
            title = "4. Bandabsage + getrennte Ersatzband simulieren",
            description = "Markiert das Test-Konzert als ABGESAGT (Alarm wird storniert, Favoritenherz bleibt) und ergänzt eine getrennte Ersatzband ohne Favorit/Alarm.",
        ),
        AlarmLabScenarioInfo(
            id = SCENARIO_FIRST_TIME_SCHEDULE,
            title = "5. Erstmals terminierten Favoriten testen (2-stufig)",
            description = "1. Tipp: Favorit ohne Uhrzeit (kein Alarm). 2. Tipp: Uhrzeit bestätigt (Alarm wird erstmals eingerichtet).",
        ),
        AlarmLabScenarioInfo(
            id = SCENARIO_CLEAR_LAB_EVENTS,
            title = "6. Nur Alarm-Test-Events entfernen",
            description = "Storniert gezielt nur Labor-Alarme (`archivetest_alarm_*`). Deine echten Favoriten und übernommenen Testpakete bleiben erhalten.",
        ),
    )

    fun isLabEventId(eventId: String): Boolean = eventId.startsWith("archivetest_alarm_")

    fun toggleLabFavorite(
        context: Context,
        eventId: String,
        year: Int,
        clock: Clock = Clock.system(FESTIVAL_ZONE),
    ): AlarmReconciliationResult {
        val labPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentFavs = getLabFavoriteIds(context, year).toMutableSet()
        if (eventId in currentFavs) {
            currentFavs.remove(eventId)
        } else {
            currentFavs.add(eventId)
        }
        labPrefs.edit()
            .putInt(KEY_YEAR, year)
            .putStringSet(KEY_FAVORITES_SET, currentFavs.toSet())
            .commit()
        return reconcileAlarmsFromActivePackage(
            context = context,
            clock = clock,
            forceReschedule = false,
        )
    }

    fun getLabKnownEventIds(context: Context): Set<String> {
        return setOf(EVENT_ID_BAND, EVENT_ID_SIGNING, EVENT_ID_REPLACEMENT, EVENT_ID_UNSCHEDULED)
    }

    fun getLabFavoriteIds(context: Context, year: Int): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val storedYear = prefs.getInt(KEY_YEAR, -1)
        if (storedYear != -1 && storedYear != year) return emptySet()
        return prefs.getStringSet(KEY_FAVORITES_SET, emptySet())?.toSet() ?: emptySet()
    }

    fun getMergedAlarmLabBands(
        context: Context,
        year: Int,
        baseBands: List<FestivalBand>,
    ): List<FestivalBand> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val storedYear = prefs.getInt(KEY_YEAR, -1)
        if (storedYear != -1 && storedYear != year) return baseBands
        val labEvents = loadLabEvents(context)
        if (labEvents.isEmpty()) return baseBands
        val labIds = labEvents.map { it.id }.toSet()
        val labFavs = getLabFavoriteIds(context, year)
        val enrichedLab = labEvents.map { it.copy(isFavorite = it.id in labFavs) }
        return baseBands.filterNot { it.id in labIds } + enrichedLab
    }

    fun getStatusSummary(context: Context): String {
        val syncState = SharedPrefsAlarmSyncStorage(context).load()
        val labEvents = loadLabEvents(context)
        val formatter = DateTimeFormatter.ofPattern("HH:mm:ss 'Uhr'")
        val activeTracked = syncState.trackedAlarms.values.sortedBy { it.triggerEpochMilli }
        val nextAlarmText = activeTracked.firstOrNull()?.let { rec ->
            val timeStr = Instant.ofEpochMilli(rec.triggerEpochMilli).atZone(FESTIVAL_ZONE).format(formatter)
            "${rec.bandName} (${rec.stage}) um $timeStr"
        } ?: "Kein aktiver Systemalarm getrackt"

        val pendingText = if (syncState.hasPendingSync) "Ausstehend ⚠️" else "Synchronisiert ✓"
        return "Aktive App-Alarme: ${activeTracked.size} · Labor-Events: ${labEvents.size}\n" +
            "Abgleichstatus: $pendingText\n" +
            "Nächster Alarm: $nextAlarmText"
    }

    fun runScenario(
        context: Context,
        scenarioId: String,
        activeYear: Int,
        clock: Clock = Clock.system(FESTIVAL_ZONE),
    ): AlarmLabActionFeedback {
        val festPrefs = context.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)
        val reminderMinutes = festPrefs.getInt("reminder_minutes", 5)
        val leadMinutesForTrigger = if (reminderMinutes > 0) reminderMinutes else 5
        val nowInstant = clock.instant()
        val labPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val currentEvents = loadLabEvents(context).associateBy { it.id }.toMutableMap()
        val currentFavs = getLabFavoriteIds(context, activeYear).toMutableSet()

        val actionDescription = when (scenarioId) {
            SCENARIO_CREATE_SHORT_ALARMS -> {
                val bandStart = nowInstant.plusSeconds((leadMinutesForTrigger * 60L) + 45L)
                    .atZone(FESTIVAL_ZONE).toLocalDateTime()
                val bandEnd = bandStart.plusMinutes(45)

                val signingStart = nowInstant.plusSeconds((leadMinutesForTrigger * 60L) + 90L)
                    .atZone(FESTIVAL_ZONE).toLocalDateTime()
                val signingEnd = signingStart.plusMinutes(30)

                currentEvents[EVENT_ID_BAND] = FestivalBand(
                    id = EVENT_ID_BAND,
                    name = "Archiv-Test: Kurz-Alarm Band",
                    stage = "Dark Stage",
                    startTime = bandStart,
                    endTime = bandEnd,
                    dayDate = bandStart.toLocalDate().toString(),
                    type = EventType.BAND,
                    genre = "Alarm-Testband",
                    bandId = "band_archivetest_alarm_1",
                    status = EventStatus.SCHEDULED,
                )
                currentEvents[EVENT_ID_SIGNING] = FestivalBand(
                    id = EVENT_ID_SIGNING,
                    name = "Archiv-Test: Kurz-Alarm (Signing)",
                    stage = "Signing Area",
                    startTime = signingStart,
                    endTime = signingEnd,
                    dayDate = signingStart.toLocalDate().toString(),
                    type = EventType.SIGNING,
                    genre = "Alarm-Test-Signing",
                    bandId = "band_archivetest_alarm_1",
                    status = EventStatus.SCHEDULED,
                )
                currentEvents.remove(EVENT_ID_REPLACEMENT)
                currentFavs.add(EVENT_ID_BAND)
                currentFavs.add(EVENT_ID_SIGNING)

                val triggerAt = bandStart.atZone(FESTIVAL_ZONE).toInstant()
                    .minusSeconds(leadMinutesForTrigger * 60L)
                    .atZone(FESTIVAL_ZONE)
                    .format(DateTimeFormatter.ofPattern("HH:mm:ss"))
                if (reminderMinutes == -1) {
                    "Labor-Events angelegt, aber Wecker ist derzeit deaktiviert (keine Alarme geplant)."
                } else {
                    "Kurz-Alarme angelegt (Auslösung Band ca. $triggerAt Uhr bei $reminderMinutes Min Vorlauf)."
                }
            }

            SCENARIO_SHIFT_TIME -> {
                val existing = currentEvents[EVENT_ID_BAND]
                if (existing == null || existing.startTime == null || existing.endTime == null) {
                    return AlarmLabActionFeedback("Bitte zuerst Schritt 1 (Kurz-Alarme anlegen) ausführen.")
                }
                val newStart = existing.startTime.plusMinutes(2)
                val newEnd = existing.endTime.plusMinutes(2)
                currentEvents[EVENT_ID_BAND] = existing.copy(
                    startTime = newStart,
                    endTime = newEnd,
                    dayDate = newStart.toLocalDate().toString(),
                    status = EventStatus.SHIFTED,
                )
                "Zeitverschiebung (+2 Min) simuliert – Erinnerung wurde an die neue Auftrittszeit angepasst."
            }

            SCENARIO_CHANGE_STAGE -> {
                val existing = currentEvents[EVENT_ID_BAND]
                if (existing == null) {
                    return AlarmLabActionFeedback("Bitte zuerst Schritt 1 (Kurz-Alarme anlegen) ausführen.")
                }
                val nextStage = if (existing.stage == "Dark Stage") "Rock Stage" else "Dark Stage"
                currentEvents[EVENT_ID_BAND] = existing.copy(stage = nextStage)
                "Bühnenwechsel auf '$nextStage' simuliert – Benachrichtigungstext aktualisiert."
            }

            SCENARIO_CANCEL_WITH_REPLACEMENT -> {
                val existing = currentEvents[EVENT_ID_BAND]
                if (existing == null) {
                    return AlarmLabActionFeedback("Bitte zuerst Schritt 1 (Kurz-Alarme anlegen) ausführen.")
                }
                currentEvents[EVENT_ID_BAND] = existing.copy(status = EventStatus.CANCELLED)
                val repStart = nowInstant.plusSeconds((leadMinutesForTrigger * 60L) + 120L)
                    .atZone(FESTIVAL_ZONE).toLocalDateTime()
                currentEvents[EVENT_ID_REPLACEMENT] = FestivalBand(
                    id = EVENT_ID_REPLACEMENT,
                    name = "Archiv-Test: Ersatzband",
                    stage = existing.stage,
                    startTime = repStart,
                    endTime = repStart.plusMinutes(45),
                    dayDate = repStart.toLocalDate().toString(),
                    type = EventType.BAND,
                    genre = "Alarm-Test-Ersatzband",
                    bandId = "band_archivetest_replacement_1",
                    status = EventStatus.SCHEDULED,
                    replacedEventId = EVENT_ID_BAND,
                )
                // Favorit bleibt auf der abgesagten Band, Ersatzband wird NICHT favorisiert!
                currentFavs.add(EVENT_ID_BAND)
                currentFavs.remove(EVENT_ID_REPLACEMENT)
                "Bandabsage simuliert: Erinnerung wegen Bandabsage deaktiviert, Favorit bleibt erhalten; Ersatzband ohne Favorit/Alarm."
            }

            SCENARIO_FIRST_TIME_SCHEDULE -> {
                val existing = currentEvents[EVENT_ID_UNSCHEDULED]
                if (existing == null || existing.startTime != null) {
                    currentEvents[EVENT_ID_UNSCHEDULED] = FestivalBand(
                        id = EVENT_ID_UNSCHEDULED,
                        name = "Archiv-Test: Neu terminiert",
                        stage = "Bühne folgt",
                        startTime = null,
                        endTime = null,
                        dayDate = null,
                        type = EventType.BAND,
                        genre = "Alarm-Test",
                        bandId = "band_archivetest_unscheduled_1",
                        status = EventStatus.ANNOUNCED,
                    )
                    currentFavs.add(EVENT_ID_UNSCHEDULED)
                    "Stufe 1: Favorit ohne Uhrzeit angelegt (noch kein Alarm). Erneut tippen für Terminbestätigung."
                } else {
                    val start = nowInstant.plusSeconds((leadMinutesForTrigger * 60L) + 60L)
                        .atZone(FESTIVAL_ZONE).toLocalDateTime()
                    currentEvents[EVENT_ID_UNSCHEDULED] = existing.copy(
                        stage = "Rock Stage",
                        startTime = start,
                        endTime = start.plusMinutes(45),
                        dayDate = start.toLocalDate().toString(),
                        status = EventStatus.SCHEDULED,
                    )
                    currentFavs.add(EVENT_ID_UNSCHEDULED)
                    "Stufe 2: Auftrittszeit erstmals bestätigt – Erinnerung wurde automatisch eingerichtet."
                }
            }

            SCENARIO_CLEAR_LAB_EVENTS -> {
                val delegate = AndroidAlarmDelegate(context, clock)
                for (id in getLabKnownEventIds(context)) {
                    try {
                        delegate.cancelByEventId(id)
                    } catch (_: Exception) {
                    }
                }
                currentEvents.clear()
                currentFavs.clear()
                saveLabState(labPrefs, activeYear, emptyList(), emptySet())
                val reconcileRes = reconcileAlarmsFromActivePackage(
                    context = context,
                    clock = clock,
                    forceReschedule = false,
                )
                return AlarmLabActionFeedback(
                    message = "Nur Alarm-Test-Events und Labor-Alarme entfernt; echte Favoriten & Testpakete blieben unberührt.",
                    reconciliationResult = reconcileRes,
                )
            }

            else -> return AlarmLabActionFeedback("Unbekanntes Alarm-Szenario: '$scenarioId'.")
        }

        saveLabState(labPrefs, activeYear, currentEvents.values.toList(), currentFavs)
        val reconcileRes = reconcileAlarmsFromActivePackage(
            context = context,
            clock = clock,
            forceReschedule = false,
        )
        val finalMsg = if (!reconcileRes.success) {
            reconcileRes.errorMessage ?: "Erinnerungen konnten noch nicht vollständig aktualisiert werden."
        } else {
            actionDescription
        }
        return AlarmLabActionFeedback(
            message = finalMsg,
            reconciliationResult = reconcileRes,
        )
    }

    private fun saveLabState(
        prefs: android.content.SharedPreferences,
        year: Int,
        events: List<FestivalBand>,
        favIds: Set<String>,
    ) {
        val arr = JSONArray()
        for (evt in events) {
            val obj = JSONObject().apply {
                put("id", evt.id)
                put("name", evt.name)
                put("stage", evt.stage)
                put("type", evt.type.name)
                put("status", evt.status.name)
                put("bandId", evt.bandId)
                put("genre", evt.genre)
                if (evt.dayDate != null) put("dayDate", evt.dayDate)
                if (evt.replacedEventId != null) put("replacedEventId", evt.replacedEventId)
                if (evt.startTime != null) {
                    put("startEpochMilli", evt.startTime.atZone(FESTIVAL_ZONE).toInstant().toEpochMilli())
                }
                if (evt.endTime != null) {
                    put("endEpochMilli", evt.endTime.atZone(FESTIVAL_ZONE).toInstant().toEpochMilli())
                }
            }
            arr.put(obj)
        }
        prefs.edit()
            .putInt(KEY_YEAR, year)
            .putString(KEY_EVENTS_JSON, arr.toString())
            .putStringSet(KEY_FAVORITES_SET, favIds.toSet())
            .commit()
    }

    private fun loadLabEvents(context: Context): List<FestivalBand> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_EVENTS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val result = mutableListOf<FestivalBand>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                val startMilli = if (obj.has("startEpochMilli")) obj.optLong("startEpochMilli", 0L) else 0L
                val endMilli = if (obj.has("endEpochMilli")) obj.optLong("endEpochMilli", 0L) else 0L
                val startLdt = if (startMilli > 0L) Instant.ofEpochMilli(startMilli).atZone(FESTIVAL_ZONE).toLocalDateTime() else null
                val endLdt = if (endMilli > 0L) Instant.ofEpochMilli(endMilli).atZone(FESTIVAL_ZONE).toLocalDateTime() else null
                val type = try { EventType.valueOf(obj.optString("type", EventType.BAND.name)) } catch (_: Exception) { EventType.BAND }
                val status = try { EventStatus.valueOf(obj.optString("status", EventStatus.SCHEDULED.name)) } catch (_: Exception) { EventStatus.SCHEDULED }
                result.add(
                    FestivalBand(
                        id = id,
                        name = obj.optString("name", id),
                        stage = obj.optString("stage", "Dark Stage"),
                        startTime = startLdt,
                        endTime = endLdt,
                        dayDate = obj.optString("dayDate", "").takeIf { it.isNotBlank() },
                        type = type,
                        genre = obj.optString("genre", "Alarm-Test"),
                        bandId = obj.optString("bandId", ""),
                        status = status,
                        replacedEventId = obj.optString("replacedEventId", "").takeIf { it.isNotBlank() },
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }
}

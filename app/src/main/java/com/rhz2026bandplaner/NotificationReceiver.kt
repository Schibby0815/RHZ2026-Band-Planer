package com.rhz2026bandplaner

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.rhz2026bandplaner.data.EventStatus
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FavoriteSaveRuntime
import com.rhz2026bandplaner.data.FestivalBand
import com.rhz2026bandplaner.data.FestivalRepositoryManager
import com.rhz2026bandplaner.data.LocalPackageStore
import com.rhz2026bandplaner.logic.AlarmDelegate
import com.rhz2026bandplaner.logic.AlarmSyncStorage
import com.rhz2026bandplaner.logic.AndroidAlarmDelegate
import com.rhz2026bandplaner.logic.FESTIVAL_ZONE
import com.rhz2026bandplaner.logic.NOTIFICATION_CHANNEL_ID
import com.rhz2026bandplaner.logic.ScheduledAlarmRecord
import com.rhz2026bandplaner.logic.SharedPrefsAlarmSyncStorage
import com.rhz2026bandplaner.logic.checkNotificationPermission
import com.rhz2026bandplaner.logic.ensureNotificationChannelExists
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

fun formatNotificationText(
    bandName: String,
    stage: String,
    isSigning: Boolean,
    startTimeEpochMilli: Long,
    endTimeEpochMilli: Long,
    nowEpochMilli: Long,
    zoneId: ZoneId = FESTIVAL_ZONE,
): Pair<String, String>? {
    val title = if (isSigning) "Autogrammstunde ✍️" else "Festival Wecker 🎸"

    // Fall C: Nach dem Ende des Events -> Keine verspätete Benachrichtigung mehr senden!
    if (endTimeEpochMilli > 0L && nowEpochMilli >= endTimeEpochMilli) {
        return null
    }

    val startTimeFormatted = if (startTimeEpochMilli > 0L) {
        Instant.ofEpochMilli(startTimeEpochMilli)
            .atZone(zoneId)
            .format(DateTimeFormatter.ofPattern("HH:mm"))
    } else ""

    // Fall B: Event hat bereits begonnen, ist aber noch nicht beendet (verspätete Zustellung)
    if (startTimeEpochMilli > 0L && nowEpochMilli >= startTimeEpochMilli) {
        val content = if (isSigning) {
            "Die Autogrammstunde von $bandName läuft bereits (seit $startTimeFormatted Uhr)!"
        } else {
            "$bandName spielt bereits seit $startTimeFormatted Uhr auf der $stage!"
        }
        return Pair(title, content)
    }

    // Fall A: Vor Beginn des Events -> Reguläre pünktliche/Vorab-Erinnerung
    val content = if (isSigning) {
        if (startTimeFormatted.isNotEmpty()) {
            "Die Autogrammstunde von $bandName beginnt um $startTimeFormatted Uhr ($stage)!"
        } else {
            "Die Autogrammstunde von $bandName beginnt gleich!"
        }
    } else {
        if (startTimeFormatted.isNotEmpty()) {
            "$bandName spielt um $startTimeFormatted Uhr auf der $stage!"
        } else {
            "$bandName spielt bald auf der $stage!"
        }
    }

    return Pair(title, content)
}

/**
 * Ergebnis der Live-Validierung eines ausgelösten Alarm-Broadcasts gegen das aktuell gültige Datenpaket.
 */
sealed class NotificationDeliveryDecision {
    data class Deliver(
        val title: String,
        val content: String,
        val resolvedEventId: String,
    ) : NotificationDeliveryDecision()

    data class Suppress(
        val reason: String,
        val shouldCancelStaleIntent: Boolean = false,
    ) : NotificationDeliveryDecision()
}

/**
 * Prüft zum tatsächlichen Auslösezeitpunkt strikt, ob Event-ID, Favoritenstatus, Terminidentität,
 * Alarmgeneration, Absagestatus, Vorlaufzeit und Berechtigungen weiterhin gültig sind.
 *
 * WICHTIG (Phase 09A):
 * - Verspätete Broadcasts älterer Alarmgenerationen oder verschobener Termine werden zuverlässig
 *   unterdrückt, dürfen aber NIEMALS den inzwischen neu eingeplanten gültigen Alarm desselben
 *   Events stornieren (`shouldCancelStaleIntent = false`).
 * - Eine gezielte Stornierung (`shouldCancelStaleIntent = true`) erfolgt ausschließlich dann, wenn
 *   das Event im aktuellen Datenstand überhaupt keinen gültigen Alarm mehr besitzt (z. B. Absage,
 *   entfernter Favorit, archiviertes Jahr, Erinnerungen ausgeschaltet oder Event beendet ohne
 *   neueren zukünftigen Alarm).
 */
object NotificationDeliveryValidator {
    private const val SCHEDULE_DRIFT_TOLERANCE_MILLIS = 60_000L
    private const val EARLY_TRIGGER_TOLERANCE_MILLIS = 120_000L

    fun evaluate(
        eventId: String?,
        intentStartEpochMilli: Long,
        intentEndEpochMilli: Long,
        activeBandsInActiveYear: List<FestivalBand>,
        favoriteEventIdsInActiveYear: Set<String>,
        isActiveYearArchived: Boolean,
        reminderMinutes: Int,
        isNotificationPermitted: Boolean,
        nowEpochMilli: Long,
        zoneId: ZoneId = FESTIVAL_ZONE,
        intentAlarmGeneration: Long = 0L,
        intentTriggerEpochMilli: Long = 0L,
        trackedAlarm: ScheduledAlarmRecord? = null,
    ): NotificationDeliveryDecision {
        if (!isNotificationPermitted) {
            return NotificationDeliveryDecision.Suppress(
                reason = "Benachrichtigungsberechtigung oder Kanal gesperrt.",
                shouldCancelStaleIntent = false,
            )
        }
        if (reminderMinutes == -1) {
            return NotificationDeliveryDecision.Suppress(
                reason = "Erinnerungsfunktion ist ausgeschaltet.",
                shouldCancelStaleIntent = true,
            )
        }
        if (isActiveYearArchived) {
            return NotificationDeliveryDecision.Suppress(
                reason = "Aktives Festivaljahr ist archiviert.",
                shouldCancelStaleIntent = true,
            )
        }
        if (eventId.isNullOrBlank()) {
            return NotificationDeliveryDecision.Suppress(
                reason = "Fehlende Event-ID im Broadcast (veralteter PendingIntent).",
                shouldCancelStaleIntent = false,
            )
        }
        if (eventId !in favoriteEventIdsInActiveYear) {
            return NotificationDeliveryDecision.Suppress(
                reason = "Event '$eventId' ist kein Favorit mehr.",
                shouldCancelStaleIntent = true,
            )
        }

        val currentBand = activeBandsInActiveYear.firstOrNull { it.id == eventId }
            ?: return NotificationDeliveryDecision.Suppress(
                reason = "Event '$eventId' existiert im aktuell gültigen aktiven Festivaljahr nicht mehr.",
                shouldCancelStaleIntent = true,
            )

        if (currentBand.status == EventStatus.CANCELLED) {
            return NotificationDeliveryDecision.Suppress(
                reason = "Event '$eventId' wurde abgesagt.",
                shouldCancelStaleIntent = true,
            )
        }

        val startTime = currentBand.startTime
        val endTime = currentBand.endTime
        if (startTime == null || endTime == null || !endTime.isAfter(startTime)) {
            return NotificationDeliveryDecision.Suppress(
                reason = "Event '$eventId' ist nicht vollständig terminiert.",
                shouldCancelStaleIntent = true,
            )
        }

        val actualStartEpoch = startTime.atZone(zoneId).toInstant().toEpochMilli()
        val actualEndEpoch = endTime.atZone(zoneId).toInstant().toEpochMilli()
        val expectedTriggerEpoch = actualStartEpoch - (reminderMinutes * 60_000L)

        // Bereits vollständig beendetes Event nicht melden (nur stornieren, wenn kein neuerer Zukunfts-Alarm existiert)
        if (nowEpochMilli >= actualEndEpoch) {
            val hasNewerFutureTracked = trackedAlarm != null &&
                trackedAlarm.endEpochMilli > nowEpochMilli &&
                (intentAlarmGeneration <= 0L || trackedAlarm.alarmGeneration > intentAlarmGeneration)
            return NotificationDeliveryDecision.Suppress(
                reason = "Event '$eventId' ist bereits beendet.",
                shouldCancelStaleIntent = !hasNewerFutureTracked,
            )
        }

        // Ab hier ist das Event weiterhin ein gültiger, aktiver, favorisierter Zukunftstermin!
        // Veraltete Broadcasts werden daher strikt unterdrückt, stornieren aber NIEMALS den aktuellen PendingIntent.

        // 1. Eindeutige Prüfung der Alarmgeneration gegen den aktuell getrackten Alarm
        if (trackedAlarm != null && intentAlarmGeneration > 0L && intentAlarmGeneration != trackedAlarm.alarmGeneration) {
            return NotificationDeliveryDecision.Suppress(
                reason = "Veralteter Broadcast: Alarmgeneration ($intentAlarmGeneration) weicht von aktueller Generation (${trackedAlarm.alarmGeneration}) ab.",
                shouldCancelStaleIntent = false,
            )
        }

        // Legacy-Broadcast ohne Generation nach bereits erfolgter Neuplanung einer neuen Generation prüfen
        if (trackedAlarm != null && trackedAlarm.alarmGeneration > 0L && intentAlarmGeneration <= 0L) {
            val startDiffersFromTracked = intentStartEpochMilli > 0L &&
                abs(intentStartEpochMilli - trackedAlarm.startEpochMilli) > SCHEDULE_DRIFT_TOLERANCE_MILLIS
            val triggerDiffersFromTracked = intentTriggerEpochMilli > 0L &&
                abs(intentTriggerEpochMilli - trackedAlarm.triggerEpochMilli) > SCHEDULE_DRIFT_TOLERANCE_MILLIS
            val muchEarlierThanTracked = nowEpochMilli < trackedAlarm.triggerEpochMilli - EARLY_TRIGGER_TOLERANCE_MILLIS
            if (startDiffersFromTracked || triggerDiffersFromTracked || muchEarlierThanTracked) {
                return NotificationDeliveryDecision.Suppress(
                    reason = "Veralteter Broadcast ohne Alarmgeneration weicht vom aktuell geplanten Alarm ab.",
                    shouldCancelStaleIntent = false,
                )
            }
        }

        // 2. Schutz gegen veraltete Broadcasts nach Zeit- oder Tagesverschiebung (aktuellen Alarm NICHT stornieren!)
        if (intentStartEpochMilli > 0L && abs(intentStartEpochMilli - actualStartEpoch) > SCHEDULE_DRIFT_TOLERANCE_MILLIS) {
            return NotificationDeliveryDecision.Suppress(
                reason = "Veralteter Broadcast: Startzeit des Events wurde verschoben (neuer Alarm bleibt erhalten).",
                shouldCancelStaleIntent = false,
            )
        }
        if (intentEndEpochMilli > 0L && abs(intentEndEpochMilli - actualEndEpoch) > SCHEDULE_DRIFT_TOLERANCE_MILLIS) {
            return NotificationDeliveryDecision.Suppress(
                reason = "Veralteter Broadcast: Endzeit des Events wurde geändert (neuer Alarm bleibt erhalten).",
                shouldCancelStaleIntent = false,
            )
        }

        // 3. Schutz gegen veraltete Broadcasts nach Änderung der Vorlaufzeit (aktuellen Alarm NICHT stornieren!)
        if (intentTriggerEpochMilli > 0L && abs(intentTriggerEpochMilli - expectedTriggerEpoch) > SCHEDULE_DRIFT_TOLERANCE_MILLIS) {
            return NotificationDeliveryDecision.Suppress(
                reason = "Veralteter Broadcast: Auslösezeitpunkt weicht von der aktuellen Vorlaufzeit ab (neuer Alarm bleibt erhalten).",
                shouldCancelStaleIntent = false,
            )
        }
        if (nowEpochMilli < expectedTriggerEpoch - EARLY_TRIGGER_TOLERANCE_MILLIS) {
            return NotificationDeliveryDecision.Suppress(
                reason = "Veralteter Broadcast: Auslösung liegt deutlich vor der aktuellen Vorlaufzeit (neuer Alarm bleibt erhalten).",
                shouldCancelStaleIntent = false,
            )
        }

        // Immer die aktuellsten Namen & Bühnen aus dem gültigen Datenpaket verwenden
        val effectiveStage = if (currentBand.type == EventType.SIGNING) {
            currentBand.stage.ifBlank { "Autogrammstunde" }
        } else {
            currentBand.stage.ifBlank { "Bühne" }
        }

        val textPair = formatNotificationText(
            bandName = currentBand.name,
            stage = effectiveStage,
            isSigning = currentBand.type == EventType.SIGNING,
            startTimeEpochMilli = actualStartEpoch,
            endTimeEpochMilli = actualEndEpoch,
            nowEpochMilli = nowEpochMilli,
            zoneId = zoneId,
        ) ?: return NotificationDeliveryDecision.Suppress(
            reason = "Event ist bereits beendet.",
            shouldCancelStaleIntent = false,
        )

        return NotificationDeliveryDecision.Deliver(
            title = textPair.first,
            content = textPair.second,
            resolvedEventId = currentBand.id,
        )
    }
}

class NotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext ?: context
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = appContext.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)
                val coordinator = FavoriteSaveRuntime.getOrCreate(appContext, prefs)
                coordinator.runExclusiveWithFavorites {
                    handleAlarmBroadcastInternal(appContext, intent)
                }
            } catch (e: SecurityException) {
                e.printStackTrace()
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                pendingResult.finish()
            }
        }
    }

    internal fun handleAlarmBroadcastInternal(
        context: Context,
        intent: Intent,
        localStore: LocalPackageStore? = null,
        syncStorage: AlarmSyncStorage = SharedPrefsAlarmSyncStorage(context),
        alarmDelegate: AlarmDelegate = AndroidAlarmDelegate(context),
        nowEpochMilli: Long = System.currentTimeMillis(),
        isNotificationPermittedOverride: Boolean? = null,
        postSystemNotification: Boolean = true,
    ): NotificationDeliveryDecision {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return NotificationDeliveryDecision.Suppress("NotificationManager nicht verfügbar.")

        val isPermitted = isNotificationPermittedOverride ?: checkNotificationPermission(context)
        if (!isPermitted) {
            return NotificationDeliveryDecision.Suppress("Benachrichtigungsberechtigung oder Kanal gesperrt.")
        }

        val prefs = context.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)
        val reminderMinutes = prefs.getInt("reminder_minutes", 5)

        val eventId = intent.getStringExtra("EVENT_ID")
        val notificationId = intent.getIntExtra("NOTIFICATION_ID", 0)
        val startTimeEpochMilli = intent.getLongExtra("START_TIME_EPOCH", 0L)
        val endTimeEpochMilli = intent.getLongExtra("END_TIME_EPOCH", 0L)
        val alarmGeneration = intent.getLongExtra(EXTRA_ALARM_GENERATION, 0L)
        val triggerTimeEpochMilli = intent.getLongExtra(EXTRA_TRIGGER_TIME_EPOCH, 0L)

        val snapshot = FestivalRepositoryManager.loadActiveAlarmPackageSync(
            context = context,
            localStore = localStore,
        ) ?: return NotificationDeliveryDecision.Suppress("Aktives Datenpaket konnte nicht geladen werden.")

        val trackedAlarm = if (!eventId.isNullOrBlank()) {
            syncStorage.load().trackedAlarms[eventId]
        } else {
            null
        }

        val decision = NotificationDeliveryValidator.evaluate(
            eventId = eventId,
            intentStartEpochMilli = startTimeEpochMilli,
            intentEndEpochMilli = endTimeEpochMilli,
            activeBandsInActiveYear = snapshot.bandsInActiveYear,
            favoriteEventIdsInActiveYear = snapshot.favoriteIdsInActiveYear,
            isActiveYearArchived = snapshot.isActiveYearArchived,
            reminderMinutes = reminderMinutes,
            isNotificationPermitted = isPermitted,
            nowEpochMilli = nowEpochMilli,
            zoneId = FESTIVAL_ZONE,
            intentAlarmGeneration = alarmGeneration,
            intentTriggerEpochMilli = triggerTimeEpochMilli,
            trackedAlarm = trackedAlarm,
        )

        when (decision) {
            is NotificationDeliveryDecision.Suppress -> {
                if (decision.shouldCancelStaleIntent && !eventId.isNullOrBlank()) {
                    try {
                        alarmDelegate.cancelByEventId(eventId)
                    } catch (_: Exception) {
                        // Best-effort cleanup eines tatsächlich obsoleten PendingIntents
                    }
                }
            }
            is NotificationDeliveryDecision.Deliver -> {
                if (postSystemNotification) {
                    ensureNotificationChannelExists(context)
                    val activityIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                    val pendingIntent = PendingIntent.getActivity(
                        context,
                        0,
                        activityIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )

                    val notification = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                        .setContentTitle(decision.title)
                        .setContentText(decision.content)
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setContentIntent(pendingIntent)
                        .setAutoCancel(true)
                        .build()

                    notificationManager.notify(notificationId, notification)
                }
            }
        }
        return decision
    }

    companion object {
        const val EXTRA_ALARM_GENERATION = "ALARM_GENERATION"
        const val EXTRA_TRIGGER_TIME_EPOCH = "TRIGGER_TIME_EPOCH"
    }
}

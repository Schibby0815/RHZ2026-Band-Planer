package com.rhz2026bandplaner.logic

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.rhz2026bandplaner.MainActivity
import com.rhz2026bandplaner.NotificationReceiver
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FavoriteTimelineItem
import com.rhz2026bandplaner.data.FestivalBand
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneId

val FESTIVAL_ZONE: ZoneId = ZoneId.of("Europe/Berlin")
const val NOTIFICATION_CHANNEL_ID = "rockharz_alerts"

fun ensureNotificationChannelExists(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val existingChannel = notificationManager.getNotificationChannel(NOTIFICATION_CHANNEL_ID)
        if (existingChannel == null) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Festival Wecker",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Benachrichtigungen für Band-Starts"
                enableLights(true)
                enableVibration(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            notificationManager.createNotificationChannel(channel)
        }
    }
}

fun isNotificationChannelBlocked(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        ensureNotificationChannelExists(context)
        val channel = notificationManager.getNotificationChannel(NOTIFICATION_CHANNEL_ID)
        return channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE
    }
    return false
}

fun checkNotificationPermission(context: Context): Boolean {
    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        ?: return false

    val appNotificationsEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            && notificationManager.areNotificationsEnabled()
    } else {
        notificationManager.areNotificationsEnabled()
    }

    if (!appNotificationsEnabled) return false

    if (isNotificationChannelBlocked(context)) {
        return false
    }

    return true
}

fun checkExactAlarmPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        alarmManager?.canScheduleExactAlarms() ?: true
    } else {
        true
    }
}

interface AlarmDelegate {
    fun schedule(band: FestivalBand, triggerTimeEpochMilli: Long, minutesBefore: Int, isExact: Boolean = true)
    fun scheduleWithGeneration(
        band: FestivalBand,
        triggerTimeEpochMilli: Long,
        minutesBefore: Int,
        isExact: Boolean = true,
        alarmGeneration: Long = 0L,
    ) {
        schedule(band, triggerTimeEpochMilli, minutesBefore, isExact)
    }

    fun cancel(band: FestivalBand)

    /**
     * Storniert gezielt einen eigenen Alarm anhand seiner stabilen Event-ID
     * (z. B. wenn ein Event nach einem Datenupdate oder Rückfall nicht mehr im Paket vorkommt).
     */
    fun cancelByEventId(eventId: String) {
        cancel(
            FestivalBand(
                id = eventId,
                name = "",
                stage = "",
                startTime = null,
                endTime = null,
            )
        )
    }
}

class AndroidAlarmDelegate(
    private val context: Context,
    private val clock: Clock = Clock.system(FESTIVAL_ZONE),
    private val throwOnFailure: Boolean = false,
) : AlarmDelegate {
    override fun schedule(band: FestivalBand, triggerTimeEpochMilli: Long, minutesBefore: Int, isExact: Boolean) {
        scheduleWithGeneration(band, triggerTimeEpochMilli, minutesBefore, isExact, alarmGeneration = 0L)
    }

    override fun scheduleWithGeneration(
        band: FestivalBand,
        triggerTimeEpochMilli: Long,
        minutesBefore: Int,
        isExact: Boolean,
        alarmGeneration: Long,
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: run {
            if (throwOnFailure) throw IllegalStateException("AlarmManager nicht verfügbar.")
            return
        }

        if (band.status == com.rhz2026bandplaner.data.EventStatus.CANCELLED) {
            cancel(band)
            return
        }

        val nowMilli = clock.millis()
        if (triggerTimeEpochMilli <= nowMilli) {
            // Keine neuen Alarme für vergangene Festivalveranstaltungen oder verstrichene Vorlaufzeit
            return
        }

        val startTime = band.startTime ?: return
        val endTime = band.endTime ?: return
        if (!endTime.isAfter(startTime)) return

        val startEpochMilli = startTime
            .atZone(FESTIVAL_ZONE)
            .toInstant()
            .toEpochMilli()

        val endEpochMilli = endTime
            .atZone(FESTIVAL_ZONE)
            .toInstant()
            .toEpochMilli()

        if (endEpochMilli <= nowMilli) {
            // Event bereits abgelaufen
            return
        }

        val notificationId = com.rhz2026bandplaner.data.AlarmIdRegistry.getOrCreateAlarmId(context, band.id)
        val dataUri = com.rhz2026bandplaner.data.AlarmIdRegistry.createPendingIntentDataUri(band.id)
        val displayStage = if (band.type == EventType.SIGNING) {
            band.stage.ifBlank { "Autogrammstunde" }
        } else {
            band.stage
        }

        val intent = Intent(context, NotificationReceiver::class.java).apply {
            data = dataUri
            putExtra("BAND_NAME", band.name)
            putExtra("STAGE", displayStage)
            putExtra("MINUTES_BEFORE", minutesBefore)
            putExtra("NOTIFICATION_ID", notificationId)
            putExtra("EVENT_ID", band.id)
            putExtra("IS_SIGNING", band.type == EventType.SIGNING)
            putExtra("START_TIME_EPOCH", startEpochMilli)
            putExtra("END_TIME_EPOCH", endEpochMilli)
            putExtra("EVENT_YEAR", startTime.year)
            putExtra(NotificationReceiver.EXTRA_TRIGGER_TIME_EPOCH, triggerTimeEpochMilli)
            if (alarmGeneration > 0L) {
                putExtra(NotificationReceiver.EXTRA_ALARM_GENERATION, alarmGeneration)
            }
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        // showIntent für AlarmClockInfo: Öffnet MainActivity beim Klick auf die Systemuhr/Sperrbildschirm-Anzeige
        val showIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val showPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (isExact && alarmManager.canScheduleExactAlarms()) {
                    val info = AlarmManager.AlarmClockInfo(triggerTimeEpochMilli, showPendingIntent)
                    alarmManager.setAlarmClock(info, pendingIntent)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTimeEpochMilli, pendingIntent)
                }
            } else {
                val info = AlarmManager.AlarmClockInfo(triggerTimeEpochMilli, showPendingIntent)
                alarmManager.setAlarmClock(info, pendingIntent)
            }
        } catch (e: SecurityException) {
            if (throwOnFailure) throw e
            e.printStackTrace()
        } catch (e: Exception) {
            if (throwOnFailure) throw e
            e.printStackTrace()
        }
    }

    override fun cancel(band: FestivalBand) {
        cancelByEventId(band.id)
    }

    override fun cancelByEventId(eventId: String) {
        if (eventId.isBlank()) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        // 1. Storniere den aktuellen Registratur-Alarm (NUR wenn ID bereits in Registry existiert; erzeugt keine neue ID)
        val existingNotificationId = try {
            com.rhz2026bandplaner.data.AlarmIdRegistry.getExistingAlarmId(context, eventId)
        } catch (e: Exception) {
            if (throwOnFailure) throw e
            null
        }
        if (existingNotificationId != null) {
            val dataUri = com.rhz2026bandplaner.data.AlarmIdRegistry.createPendingIntentDataUri(eventId)
            val intent = Intent(context, NotificationReceiver::class.java).apply { data = dataUri }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                existingNotificationId,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            try {
                if (pendingIntent != null) {
                    alarmManager.cancel(pendingIntent)
                    pendingIntent.cancel()
                }
            } catch (e: SecurityException) {
                if (throwOnFailure) throw e
                e.printStackTrace()
            } catch (e: Exception) {
                if (throwOnFailure) throw e
                e.printStackTrace()
            }
        }

        // 2. Tatsächliche alte Alt-IDs über das verifizierte Legacy-Mapping ermitteln
        val seedMapping = com.rhz2026bandplaner.data.Legacy2026IdentitySeed.LEGACY_TO_NEW_EVENT_ID_MAP
        val reverseMapping = seedMapping.entries.associate { (legacyId, newId) -> newId to legacyId }

        val legacyId = reverseMapping[eventId] ?: if (seedMapping.containsKey(eventId)) eventId else null

        // 3. Stornieren alter PendingIntents ausschließlich mit FLAG_NO_CREATE (keine neuen PendingIntents erzeugen)
        // Unbekannte oder mehrdeutige Alt-Alarme (HISTORICAL_CONFLICT_IDS) nicht unkontrolliert löschen
        if (legacyId != null && !com.rhz2026bandplaner.data.FavoritesMigrationHelper.HISTORICAL_CONFLICT_IDS.contains(legacyId)) {
            val legacyNotificationId = com.rhz2026bandplaner.data.AlarmIdRegistry.getLegacyNotificationId(legacyId)
            val legacyIntent = Intent(context, NotificationReceiver::class.java)
            val legacyPendingIntent = PendingIntent.getBroadcast(
                context,
                legacyNotificationId,
                legacyIntent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            try {
                if (legacyPendingIntent != null) {
                    alarmManager.cancel(legacyPendingIntent)
                    legacyPendingIntent.cancel()
                }
            } catch (e: Exception) {
                if (throwOnFailure) throw e
                e.printStackTrace()
            }
        }
    }
}

class AlarmScheduler(
    private val delegate: AlarmDelegate,
    private val clock: Clock = Clock.system(FESTIVAL_ZONE),
) {
    fun reconcile(
        allBands: List<FestivalBand>,
        favoriteBandIds: Set<String>,
        reminderMinutes: Int,
        isNotificationPermitted: Boolean = true,
        isExactAlarmPermitted: Boolean = true,
    ) {
        val nowMilli = clock.millis()

        for (band in allBands) {
            val isFavorite = favoriteBandIds.contains(band.id)
            val startTime = band.startTime
            val endTime = band.endTime
            val isSchedulable = reminderMinutes != -1 &&
                isNotificationPermitted &&
                isFavorite &&
                band.status != com.rhz2026bandplaner.data.EventStatus.CANCELLED &&
                startTime != null &&
                endTime != null &&
                endTime.isAfter(startTime)

            if (isSchedulable) {
                val triggerTimeEpochMilli = startTime!!
                    .atZone(FESTIVAL_ZONE)
                    .toInstant()
                    .toEpochMilli() - (reminderMinutes * 60 * 1000L)

                if (triggerTimeEpochMilli > nowMilli) {
                    delegate.schedule(band, triggerTimeEpochMilli, reminderMinutes, isExactAlarmPermitted)
                } else {
                    delegate.cancel(band)
                }
            } else {
                delegate.cancel(band)
            }
        }
    }
}

/**
 * Zentrale, idempotente Alarmabgleichs-Funktion gegen die gemeinsame gültige Datenquelle
 * (aktives Online-Paket -> Rückfallpaket -> gebündelte App-Assets) für das tatsächliche aktive
 * (nicht-archivierte) Festivaljahr.
 */
fun reconcileAlarmsFromActivePackage(
    context: Context,
    clock: Clock = Clock.system(FESTIVAL_ZONE),
    localStore: com.rhz2026bandplaner.data.LocalPackageStore? = null,
    syncStorage: AlarmSyncStorage = SharedPrefsAlarmSyncStorage(context),
    delegateOverride: AlarmDelegate? = null,
    forceReschedule: Boolean = false,
    preloadedOnlinePackage: com.rhz2026bandplaner.data.LoadedLocalOnlinePackage? = null,
    isNotificationPermittedOverride: Boolean? = null,
    isExactAlarmPermittedOverride: Boolean? = null,
): AlarmReconciliationResult {
    if (com.rhz2026bandplaner.data.FestivalRepositoryManager.isLocked()) {
        return AlarmReconciliationResult(
            success = false,
            activeYear = null,
            scheduledCount = 0,
            updatedCount = 0,
            cancelledCount = 0,
            unchangedCount = 0,
            failedEventIds = emptyList(),
            errorMessage = "Favoritenspeicher ist gesperrt – keine Alarmänderungen ausgeführt.",
            targetKey = null,
            impactSummary = AlarmImpactSummary(),
        )
    }

    val effectiveStore = localStore ?: com.rhz2026bandplaner.data.LocalPackageStore(context)
    val snapshot = com.rhz2026bandplaner.data.FestivalRepositoryManager.loadActiveAlarmPackageSync(
        context = context,
        clock = clock,
        localStore = effectiveStore,
        preloadedOnlinePackage = preloadedOnlinePackage,
    ) ?: return AlarmReconciliationResult(
        success = false,
        activeYear = null,
        scheduledCount = 0,
        updatedCount = 0,
        cancelledCount = 0,
        unchangedCount = 0,
        failedEventIds = emptyList(),
        errorMessage = "Erinnerungen konnten noch nicht vollständig aktualisiert werden (Datenpaket nicht ladbar).",
        targetKey = null,
        impactSummary = AlarmImpactSummary(),
    )

    val sharedPreferences = context.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)
    val reminderMinutes = sharedPreferences.getInt("reminder_minutes", 5)
    val isNotifPermitted = isNotificationPermittedOverride ?: checkNotificationPermission(context)
    val isExactPermitted = isExactAlarmPermittedOverride ?: checkExactAlarmPermission(context)
    val delegate = delegateOverride ?: AndroidAlarmDelegate(context, clock = clock, throwOnFailure = true)

    val reconciler = DynamicAlarmReconciler(
        delegate = delegate,
        syncStorage = syncStorage,
        clock = clock,
    )

    val result = reconciler.reconcile(
        activeYear = snapshot.activeYear,
        isActiveYearArchived = snapshot.isActiveYearArchived,
        allBandsInActiveYear = snapshot.bandsInActiveYear,
        favoriteEventIds = snapshot.favoriteIdsInActiveYear,
        reminderMinutes = reminderMinutes,
        isNotificationPermitted = isNotifPermitted,
        isExactAlarmPermitted = isExactPermitted,
        packageSequence = snapshot.packageSequence,
        targetKey = snapshot.alarmSyncTargetKey,
        forceReschedule = forceReschedule || snapshot.usedFallbackPackage || snapshot.alarmSyncPending,
    )

    // Rückmeldung an LocalPackageStore (falls lokales Online-Paket aktiv ist)
    if (snapshot.activeIndexSha256 != null) {
        effectiveStore.markAlarmSyncResult(
            targetKey = snapshot.alarmSyncTargetKey,
            success = result.success,
            completedAtUtc = java.time.Instant.ofEpochMilli(clock.millis()).toString(),
            errorMessage = result.errorMessage,
        )
    }

    return result
}

fun reconcileAlarms(
    context: Context,
    clock: Clock = Clock.system(FESTIVAL_ZONE),
    allBands: List<FestivalBand>? = null,
    selectedYear: Int? = null,
    isArchived: Boolean? = null,
) {
    if (com.rhz2026bandplaner.data.FestivalRepositoryManager.isLocked()) {
        // Bei gesperrtem Favoritenspeicher: Keine Alarmänderungen ausführen!
        return
    }

    if (allBands == null) {
        reconcileAlarmsFromActivePackage(
            context = context,
            clock = clock,
            forceReschedule = true,
        )
        return
    }

    // Wenn explizit ein archiviertes Jahr übergeben wurde (z. B. Favoriten-Toggle im Archivjahr):
    // Keine Alarme für Archivjahre anlegen und aktive Alarme des aktuellen Jahres nicht stören.
    if (isArchived == true) {
        val delegate = AndroidAlarmDelegate(context, clock = clock, throwOnFailure = false)
        for (band in allBands) {
            delegate.cancel(band)
        }
        return
    }

    val result = reconcileAlarmsFromActivePackage(
        context = context,
        clock = clock,
        forceReschedule = false,
    )
    if (!result.success && !result.errorMessage.isNullOrBlank()) {
        throw IllegalStateException(result.errorMessage)
    }
}

fun buildFavoriteTimeline(bandsInDay: List<FestivalBand>): List<FavoriteTimelineItem> {
    if (bandsInDay.isEmpty()) return emptyList()

    val bandsWithTime = bandsInDay.filter { it.startTime != null }
    val bandsWithoutTime = bandsInDay.filter { it.startTime == null }.sortedBy { it.name.lowercase() }

    // 1. Sortieren (Festivaltagesgrenze einheitlich 06:00 Uhr)
    val sortedBands = bandsWithTime.sortedBy { band ->
        val st = band.startTime!!
        if (st.hour < 6) st.plusDays(1) else st
    }

    // 2. Cluster bilden (Alle Events, die sich zeitlich überschneiden)
    val clusters = mutableListOf<MutableList<FestivalBand>>()
    for (band in sortedBands) {
        if (clusters.isEmpty()) {
            clusters.add(mutableListOf(band))
        } else {
            val lastCluster = clusters.last()
            val validEndTimes = lastCluster.mapNotNull { it.endTime }
            val clusterEnd = if (validEndTimes.isNotEmpty()) validEndTimes.maxOrNull()!! else lastCluster.maxOf { it.startTime!! }

            // Wenn das neue Event vor dem Ende des aktuellen Clusters startet -> hinzufügen
            if (band.startTime!!.isBefore(clusterEnd)) {
                lastCluster.add(band)
            } else {
                clusters.add(mutableListOf(band))
            }
        }
    }

    val timeline = mutableListOf<FavoriteTimelineItem>()
    var lastEndTime: LocalDateTime? = null

    for (cluster in clusters) {
        val hasBand = cluster.any { it.type == EventType.BAND }
        val hasSigning = cluster.any { it.type == EventType.SIGNING }

        val itemToAdd: FavoriteTimelineItem = if (hasBand && hasSigning) {
            val bands = cluster.filter { it.type == EventType.BAND }
            val signings = cluster.filter { it.type == EventType.SIGNING }
            FavoriteTimelineItem.ConflictItem(bands, signings)
        } else {
            // Wenn nur Bands oder nur Signings im Cluster sind, einzeln hinzufügen
            cluster.forEach { band ->
                // Lücken-Logik innerhalb des Clusters
                addGapIfNecessary(timeline, lastEndTime, band.startTime!!)
                timeline.add(FavoriteTimelineItem.BandItem(band))
                lastEndTime = band.endTime
            }
            continue // Bereits hinzugefügt
        }

        // Lücken-Logik vor dem Cluster
        val currentStartTime = cluster.minOf { it.startTime!! }
        addGapIfNecessary(timeline, lastEndTime, currentStartTime)

        timeline.add(itemToAdd)
        val allEndTimes = cluster.map { it.endTime }
        lastEndTime = if (allEndTimes.all { it != null }) {
            cluster.maxOf { it.endTime!! }
        } else {
            null
        }
    }
    
    // Add events without specific times at the end of the timeline
    bandsWithoutTime.forEach { band ->
        timeline.add(FavoriteTimelineItem.BandItem(band))
    }

    return timeline
}

private fun addGapIfNecessary(timeline: MutableList<FavoriteTimelineItem>, lastEnd: LocalDateTime?, currentStart: LocalDateTime) {
    if (lastEnd != null) {
        val totalMinutes = java.time.Duration.between(lastEnd, currentStart).toMinutes()
        if (totalMinutes > 5) {
            timeline.add(
                FavoriteTimelineItem.FreeTimeItem(
                    durationInMinutes = totalMinutes,
                    from = lastEnd.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
                    to = currentStart.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
                ),
            )
        }
    }
}

fun scheduleNotification(context: Context, band: FestivalBand, minutesBefore: Int) {
    if (minutesBefore == -1) {
        cancelNotification(context, band)
        return
    }
    val startTime = band.startTime ?: return
    val triggerTime = startTime
        .atZone(FESTIVAL_ZONE)
        .toInstant()
        .toEpochMilli() - (minutesBefore * 60 * 1000L)

    if (triggerTime > System.currentTimeMillis()) {
        AndroidAlarmDelegate(context).schedule(
            band = band,
            triggerTimeEpochMilli = triggerTime,
            minutesBefore = minutesBefore,
            isExact = checkExactAlarmPermission(context),
        )
    }
}

fun cancelNotification(context: Context, band: FestivalBand) {
    AndroidAlarmDelegate(context).cancel(band)
}

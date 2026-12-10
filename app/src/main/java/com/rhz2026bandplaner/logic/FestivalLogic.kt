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
    fun cancel(band: FestivalBand)
}

class AndroidAlarmDelegate(private val context: Context) : AlarmDelegate {
    override fun schedule(band: FestivalBand, triggerTimeEpochMilli: Long, minutesBefore: Int, isExact: Boolean) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        val nowMilli = System.currentTimeMillis()
        if (triggerTimeEpochMilli <= nowMilli) {
            // Keine neuen Alarme für vergangene Festivalveranstaltungen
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

        val intent = Intent(context, NotificationReceiver::class.java).apply {
            data = dataUri
            putExtra("BAND_NAME", band.name)
            putExtra("STAGE", if (band.type == EventType.SIGNING) "Autogrammstunde" else band.stage)
            putExtra("MINUTES_BEFORE", minutesBefore)
            putExtra("NOTIFICATION_ID", notificationId)
            putExtra("EVENT_ID", band.id)
            putExtra("IS_SIGNING", band.type == EventType.SIGNING)
            putExtra("START_TIME_EPOCH", startEpochMilli)
            putExtra("END_TIME_EPOCH", endEpochMilli)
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
            e.printStackTrace()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun cancel(band: FestivalBand) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        // 1. Storniere den aktuellen Registratur-Alarm (NUR wenn ID bereits in Registry existiert; erzeugt keine neue ID)
        val existingNotificationId = com.rhz2026bandplaner.data.AlarmIdRegistry.getExistingAlarmId(context, band.id)
        if (existingNotificationId != null) {
            val dataUri = com.rhz2026bandplaner.data.AlarmIdRegistry.createPendingIntentDataUri(band.id)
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
                e.printStackTrace()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // 2. Tatsächliche alte Alt-IDs über das verifizierte Legacy-Mapping ermitteln
        val seedMapping = com.rhz2026bandplaner.data.Legacy2026IdentitySeed.LEGACY_TO_NEW_EVENT_ID_MAP
        val reverseMapping = seedMapping.entries.associate { (legacyId, newId) -> newId to legacyId }

        val legacyId = reverseMapping[band.id] ?: if (seedMapping.containsKey(band.id)) band.id else null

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
            val isSchedulable = reminderMinutes != -1 && isNotificationPermitted && isFavorite 
                && startTime != null && endTime != null && endTime.isAfter(startTime)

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

    val sharedPreferences = context.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)

    if (allBands != null) {
        val currentYear = selectedYear
            ?: allBands.firstOrNull()?.startTime?.year
            ?: sharedPreferences.getInt(com.rhz2026bandplaner.data.FestivalRepositoryManager.KEY_SELECTED_YEAR, 2026)

        val reminderMinutes = sharedPreferences.getInt("reminder_minutes", 5)
        val isNotifPermitted = checkNotificationPermission(context)
        val isExactPermitted = checkExactAlarmPermission(context)

        val delegate = AndroidAlarmDelegate(context)
        val scheduler = AlarmScheduler(delegate, clock)

        val effectiveIsArchived = isArchived ?: run {
            val repository = com.rhz2026bandplaner.data.AssetFestivalRepository(context)
            val repoResult = repository.loadBundledPackage()
            if (repoResult is com.rhz2026bandplaner.data.RepositoryResult.Success) {
                val yrData = repoResult.yearDataList.firstOrNull { it.first.year == currentYear }?.first
                if (yrData != null) com.rhz2026bandplaner.data.FestivalRepositoryManager.isYearArchived(yrData, clock) else false
            } else {
                false
            }
        }

        if (effectiveIsArchived) {
            for (band in allBands) {
                delegate.cancel(band)
            }
            return
        }

        val rawFavoriteIds = if (currentYear == 2026) {
            if (sharedPreferences.getBoolean(com.rhz2026bandplaner.data.FestivalRepositoryManager.KEY_FAVORITES_MIGRATED_2026, false)) {
                sharedPreferences.getStringSet(com.rhz2026bandplaner.data.FestivalRepositoryManager.KEY_FAVORITE_BANDS_2026, emptySet()) ?: emptySet()
            } else {
                sharedPreferences.getStringSet(com.rhz2026bandplaner.data.FestivalRepositoryManager.KEY_LEGACY_FAVORITE_BANDS, emptySet()) ?: emptySet()
            }
        } else {
            val prefKey = com.rhz2026bandplaner.data.FestivalRepositoryManager.getFavoriteKeyForYear(currentYear)
            sharedPreferences.getStringSet(prefKey, emptySet()) ?: emptySet()
        }
        
        val favoriteIds = rawFavoriteIds.map { com.rhz2026bandplaner.data.FavoritesMigrationHelper.migrateInterimId(it) }.toSet()

        scheduler.reconcile(
            allBands = allBands,
            favoriteBandIds = favoriteIds,
            reminderMinutes = reminderMinutes,
            isNotificationPermitted = isNotifPermitted,
            isExactAlarmPermitted = isExactPermitted,
        )
    } else {
        // Bei Aufruf aus BootReceiver / Systemänderungen ohne vorgegebene Bands:
        // Alle Festivaljahre aus dem Paket laden und Alarme für alle verarbeitbaren Jahre wiederherstellen
        val repository = com.rhz2026bandplaner.data.AssetFestivalRepository(context)
        val result = repository.loadBundledPackage()
        if (result !is com.rhz2026bandplaner.data.RepositoryResult.Success) return

        val reminderMinutes = sharedPreferences.getInt("reminder_minutes", 5)
        val isNotifPermitted = checkNotificationPermission(context)
        val isExactPermitted = checkExactAlarmPermission(context)
        val delegate = AndroidAlarmDelegate(context)
        val scheduler = AlarmScheduler(delegate, clock)

        val bandsMap = result.bands.associateBy { it.bandId }

        for ((yearData, events) in result.yearDataList) {
            val yr = yearData.year
            val festivalBands = events.mapNotNull { evt ->
                val band = bandsMap[evt.bandId] ?: return@mapNotNull null
                val cleanBandName = band.name
                val displayName = if (evt.type == com.rhz2026bandplaner.data.EventType.SIGNING) "$cleanBandName (Signing)" else cleanBandName
                val stage = evt.stage ?: if (evt.type == com.rhz2026bandplaner.data.EventType.SIGNING) "Signing Area" else "Bühne"
                val startTime = evt.startTime ?: return@mapNotNull null
                val endTime = evt.endTime ?: return@mapNotNull null

                com.rhz2026bandplaner.data.FestivalBand(
                    id = evt.eventId,
                    name = displayName,
                    stage = stage,
                    startTime = startTime,
                    endTime = endTime,
                    type = evt.type,
                    countryEmoji = com.rhz2026bandplaner.data.FestivalRepositoryManager.isoCodeToEmoji(band.countryCode),
                    countryName = band.country ?: "",
                    genre = band.genre ?: "",
                    foundedYear = band.foundedYear?.toString() ?: "",
                )
            }

            val rawFavoriteIds = if (yr == 2026) {
                if (sharedPreferences.getBoolean(com.rhz2026bandplaner.data.FestivalRepositoryManager.KEY_FAVORITES_MIGRATED_2026, false)) {
                    sharedPreferences.getStringSet(com.rhz2026bandplaner.data.FestivalRepositoryManager.KEY_FAVORITE_BANDS_2026, emptySet()) ?: emptySet()
                } else {
                    sharedPreferences.getStringSet(com.rhz2026bandplaner.data.FestivalRepositoryManager.KEY_LEGACY_FAVORITE_BANDS, emptySet()) ?: emptySet()
                }
            } else {
                val prefKey = com.rhz2026bandplaner.data.FestivalRepositoryManager.getFavoriteKeyForYear(yr)
                sharedPreferences.getStringSet(prefKey, emptySet()) ?: emptySet()
            }
            
            val favoriteIds = rawFavoriteIds.map { com.rhz2026bandplaner.data.FavoritesMigrationHelper.migrateInterimId(it) }.toSet()

            scheduler.reconcile(
                allBands = festivalBands,
                favoriteBandIds = favoriteIds,
                reminderMinutes = reminderMinutes,
                isNotificationPermitted = isNotifPermitted,
                isExactAlarmPermitted = isExactPermitted,
            )
        }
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

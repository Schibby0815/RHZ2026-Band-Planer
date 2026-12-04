package com.rhz2026bandplaner

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.rhz2026bandplaner.logic.FESTIVAL_ZONE
import com.rhz2026bandplaner.logic.NOTIFICATION_CHANNEL_ID
import com.rhz2026bandplaner.logic.checkNotificationPermission
import com.rhz2026bandplaner.logic.ensureNotificationChannelExists
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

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

    // Fall A: Vor Beginn des Events -> Reguläre Pünktliche/Vorab-Erinnerung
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

class NotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        if (!checkNotificationPermission(context)) {
            return
        }

        try {
            ensureNotificationChannelExists(context)

            val bandName = intent.getStringExtra("BAND_NAME") ?: "Eine Band"
            val stage = intent.getStringExtra("STAGE") ?: "Bühne"
            val notificationId = intent.getIntExtra("NOTIFICATION_ID", 0)
            val isSigning = intent.getBooleanExtra("IS_SIGNING", false)
            val startTimeEpochMilli = intent.getLongExtra("START_TIME_EPOCH", 0L)
            val endTimeEpochMilli = intent.getLongExtra("END_TIME_EPOCH", 0L)

            val textPair = formatNotificationText(
                bandName = bandName,
                stage = stage,
                isSigning = isSigning,
                startTimeEpochMilli = startTimeEpochMilli,
                endTimeEpochMilli = endTimeEpochMilli,
                nowEpochMilli = System.currentTimeMillis(),
            ) ?: return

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
                .setContentTitle(textPair.first)
                .setContentText(textPair.second)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()

            notificationManager.notify(notificationId, notification)
        } catch (e: SecurityException) {
            e.printStackTrace()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

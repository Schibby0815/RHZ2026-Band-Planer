package com.rhz2026bandplaner.data

import android.content.Context
import android.net.Uri
import java.util.zip.CRC32

object AlarmIdRegistry {
    private const val PREFS_NAME = "rockharz_alarm_id_registry"

    private val inMemoryRegistry = mutableMapOf<String, Int>()

    /**
     * Ermittelt oder verweist auf eine eindeutige, kollisionsfreie numerische Alarm-ID für ein Event.
     * Erkennt Kollisionen und verschiebt die ID bei Bedarf auf die nächste freie Zahl.
     */
    fun getOrCreateAlarmId(context: Context?, eventId: String): Int {
        if (inMemoryRegistry.containsKey(eventId)) {
            return inMemoryRegistry[eventId]!!
        }

        val prefs = context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs != null && prefs.contains(eventId)) {
            val savedId = prefs.getInt(eventId, -1)
            if (savedId > 0) {
                inMemoryRegistry[eventId] = savedId
                return savedId
            }
        }

        // Kandidat-ID berechnen anhand CRC32
        val initialCandidate = computeCandidate(eventId)
        var assignedId = initialCandidate
        val existingValues = if (prefs != null) {
            prefs.all.values.filterIsInstance<Int>().toSet() + inMemoryRegistry.values
        } else {
            inMemoryRegistry.values.toSet()
        }

        // Kollisionsbehandlung: Inkrementieren bei Kollision mit anderer eventId
        while (existingValues.contains(assignedId) || assignedId <= 0) {
            assignedId = (assignedId % (Int.MAX_VALUE - 2)) + 1
        }

        inMemoryRegistry[eventId] = assignedId
        prefs?.edit()?.putInt(eventId, assignedId)?.apply()

        return assignedId
    }

    /**
     * Berechnet eine Kandidaten-ID über CRC32. Hinweis: Raw-CRC32 allein ist nicht kollisionsfrei!
     * Die Kollisionsfreiheit wird erst durch getOrCreateAlarmId() via Registratur garantiert.
     */
    fun computeCandidate(eventId: String): Int {
        val crc = CRC32()
        crc.update(eventId.toByteArray(Charsets.UTF_8))
        val candidate = (crc.value and 0x7FFFFFFF).toInt()
        return if (candidate <= 0) 1001 else candidate
    }

    /**
     * Erzeugt einen eindeutigen Data-URI String für PendingIntents.
     */
    fun createPendingIntentDataUriString(eventId: String): String {
        return "app://rhz/event/$eventId"
    }

    /**
     * Erzeugt eine eindeutige Data-URI für PendingIntents im Android-System.
     */
    fun createPendingIntentDataUri(eventId: String): Uri {
        return Uri.parse(createPendingIntentDataUriString(eventId))
    }

    /**
     * Erzeugt ein eindeutiges Notification-Tag.
     */
    fun createNotificationTag(eventId: String): String {
        return "event_$eventId"
    }

    /**
     * Ermittelt die historische Legacy-HashCode-ID für Alt-Events zum Stornieren alter Alarme.
     */
    fun getLegacyNotificationId(legacyBandId: String): Int {
        return legacyBandId.hashCode()
    }

    fun clearInMemoryRegistry() {
        inMemoryRegistry.clear()
    }
}

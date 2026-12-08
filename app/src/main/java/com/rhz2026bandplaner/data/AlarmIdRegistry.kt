package com.rhz2026bandplaner.data

import android.content.Context
import android.net.Uri
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.CRC32

object AlarmIdRegistry {
    private const val PREFS_NAME = "rockharz_alarm_id_registry"

    private val inMemoryRegistry = ConcurrentHashMap<String, Int>()

    /**
     * Ermittelt oder verweist auf eine eindeutige, kollisionsfreie numerische Alarm-ID für ein Event.
     * Erkennt Kollisionen (über den candidateGenerator oder CRC32) und verschiebt die ID bei Bedarf
     * auf die nächste freie Zahl.
     */
    @Synchronized
    fun getOrCreateAlarmId(
        context: Context?,
        eventId: String,
        candidateGenerator: ((String) -> Int)? = null,
    ): Int {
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

        // Kandidat-ID berechnen (Standard via CRC32 oder custom Test-Generator)
        val initialCandidate = candidateGenerator?.invoke(eventId) ?: computeCandidate(eventId)
        var assignedId = initialCandidate

        val existingValues = mutableSetOf<Int>()
        if (prefs != null) {
            existingValues.addAll(prefs.all.values.filterIsInstance<Int>())
        }
        existingValues.addAll(inMemoryRegistry.values)

        // Kollisionsbehandlung: Inkremetieren bei Kollision mit anderer eventId
        while (existingValues.contains(assignedId) || assignedId <= 0) {
            assignedId = (assignedId % (Int.MAX_VALUE - 2)) + 1
        }

        inMemoryRegistry[eventId] = assignedId
        prefs?.edit()?.putInt(eventId, assignedId)?.apply()

        return assignedId
    }

    /**
     * Berechnet eine Kandidaten-ID über CRC32.
     * HINWEIS: Raw-CRC32 allein ist mathematisch NICHT kollisionsfrei!
     * Die echte Kollisionsfreiheit wird erst durch getOrCreateAlarmId() via Registratur garantiert.
     */
    fun computeCandidate(eventId: String): Int {
        val crc = CRC32()
        crc.update(eventId.toByteArray(Charsets.UTF_8))
        val candidate = (crc.value and 0x7FFFFFFF).toInt()
        return if (candidate <= 0) 1001 else candidate
    }

    /**
     * Erzeugt einen eindeutigen Data-URI String für PendingIntents im Android-System.
     */
    fun createPendingIntentDataUriString(eventId: String): String {
        return "app://rhz/event/$eventId"
    }

    /**
     * Erzeugt eine eindeutige Data-URI für PendingIntents.
     */
    fun createPendingIntentDataUri(eventId: String): Uri {
        return Uri.parse(createPendingIntentDataUriString(eventId))
    }

    /**
     * Erzeugt ein eindeutiges Notification-Tag zur Unterscheidung von Benachrichtigungen.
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

    /**
     * Prüft ein übergebenes Map-Register auf Beschädigungen/doppelte ID-Zuordnungen.
     */
    fun detectCorruptedRegistry(registryMap: Map<String, Int>): List<String> {
        val issues = mutableListOf<String>()
        val idToEvents = mutableMapOf<Int, MutableList<String>>()

        for ((eventId, assignedId) in registryMap) {
            if (assignedId <= 0) {
                issues.add("Ungültige Alarm-ID '$assignedId' für Event '$eventId'")
            }
            idToEvents.getOrPut(assignedId) { mutableListOf() }.add(eventId)
        }

        idToEvents.filter { it.value.size > 1 }.forEach { (assignedId, eventIds) ->
            issues.add("Kollisions-Beschädigung: ID '$assignedId' ist mehrfach vergeben an $eventIds")
        }

        return issues
    }

    @Synchronized
    fun clearInMemoryRegistry() {
        inMemoryRegistry.clear()
    }
}

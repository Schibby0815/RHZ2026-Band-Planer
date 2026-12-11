package com.rhz2026bandplaner.logic

import android.content.Context
import org.json.JSONObject

/**
 * Unveränderlicher Fingerabdruck eines tatsächlich von der App eingeplanten Alarms.
 * Dient der Idempotenzprüfung (keine doppelten/unnötigen Umplanungen bei identischem Stand),
 * der Erkennung von Zeit-, Tages-, Bühnen- und Statusänderungen sowie der gezielten
 * Stornierung ausschließlich eigener App-Alarme.
 */
data class ScheduledAlarmRecord(
    val eventId: String,
    val year: Int,
    val bandName: String,
    val stage: String,
    val isSigning: Boolean,
    val startEpochMilli: Long,
    val endEpochMilli: Long,
    val triggerEpochMilli: Long,
    val minutesBefore: Int,
    val isExact: Boolean,
    val packageSequence: Int = 1,
    val alarmGeneration: Long = 1L,
)

/**
 * Dauerhafter Zustand des dynamischen Alarmabgleichs (inkl. ausstehender Abgleich-Markierung
 * nach Paketaktivierung, Rückfall oder Prozessabbruch sowie monotoner Alarmgeneration).
 */
data class AlarmSyncState(
    val pendingSyncTargetKey: String? = null,
    val lastSyncedTargetKey: String? = null,
    val lastSyncedAtUtc: String? = null,
    val lastSyncError: String? = null,
    val trackedAlarms: Map<String, ScheduledAlarmRecord> = emptyMap(),
    val nextAlarmGeneration: Long = 1L,
) {
    val hasPendingSync: Boolean
        get() = !pendingSyncTargetKey.isNullOrBlank()
}

/**
 * Speicherabstraktion für [AlarmSyncState] (ermöglicht schnelle JVM-Tests und echte
 * SharedPreferences-Persistenz mit synchronem commit() unter Android).
 */
interface AlarmSyncStorage {
    fun load(): AlarmSyncState
    fun save(state: AlarmSyncState): Boolean
    fun markPending(targetKey: String, errorMessage: String? = null): Boolean {
        val current = load()
        return save(
            current.copy(
                pendingSyncTargetKey = targetKey,
                lastSyncError = errorMessage ?: current.lastSyncError,
            )
        )
    }
}

class InMemoryAlarmSyncStorage(
    initialState: AlarmSyncState = AlarmSyncState(),
    private val failNextSave: (() -> Boolean)? = null,
) : AlarmSyncStorage {
    private val lock = Any()
    private var state: AlarmSyncState = initialState
    var saveCallCount: Int = 0
        private set

    override fun load(): AlarmSyncState = synchronized(lock) { state }

    override fun save(state: AlarmSyncState): Boolean = synchronized(lock) {
        saveCallCount++
        if (failNextSave?.invoke() == true) {
            return@synchronized false
        }
        this.state = state
        true
    }
}

class SharedPrefsAlarmSyncStorage(
    private val context: Context,
    private val prefsName: String = DEFAULT_PREFS_NAME,
) : AlarmSyncStorage {

    override fun load(): AlarmSyncState = synchronized(globalLock) {
        return try {
            val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_STATE_JSON, null) ?: return@synchronized AlarmSyncState()
            AlarmSyncStateCodec.deserialize(raw)
        } catch (_: Exception) {
            AlarmSyncState()
        }
    }

    override fun save(state: AlarmSyncState): Boolean = synchronized(globalLock) {
        return try {
            val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            val encoded = AlarmSyncStateCodec.serialize(state)
            prefs.edit().putString(KEY_STATE_JSON, encoded).commit()
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val DEFAULT_PREFS_NAME = "rockharz_alarm_sync_state"
        private const val KEY_STATE_JSON = "alarm_sync_state_json"
        private val globalLock = Any()
    }
}

object AlarmSyncStateCodec {
    fun serialize(state: AlarmSyncState): String {
        val root = JSONObject()
        if (state.pendingSyncTargetKey != null) root.put("pendingSyncTargetKey", state.pendingSyncTargetKey)
        if (state.lastSyncedTargetKey != null) root.put("lastSyncedTargetKey", state.lastSyncedTargetKey)
        if (state.lastSyncedAtUtc != null) root.put("lastSyncedAtUtc", state.lastSyncedAtUtc)
        if (state.lastSyncError != null) root.put("lastSyncError", state.lastSyncError)
        root.put("nextAlarmGeneration", state.nextAlarmGeneration)

        val alarmsObj = JSONObject()
        for ((eventId, rec) in state.trackedAlarms.toSortedMap()) {
            val item = JSONObject().apply {
                put("eventId", rec.eventId)
                put("year", rec.year)
                put("bandName", rec.bandName)
                put("stage", rec.stage)
                put("isSigning", rec.isSigning)
                put("startEpochMilli", rec.startEpochMilli)
                put("endEpochMilli", rec.endEpochMilli)
                put("triggerEpochMilli", rec.triggerEpochMilli)
                put("minutesBefore", rec.minutesBefore)
                put("isExact", rec.isExact)
                put("packageSequence", rec.packageSequence)
                put("alarmGeneration", rec.alarmGeneration)
            }
            alarmsObj.put(eventId, item)
        }
        root.put("trackedAlarms", alarmsObj)
        return root.toString()
    }

    fun deserialize(raw: String): AlarmSyncState {
        return try {
            val root = JSONObject(raw)
            val pendingKey = root.optString("pendingSyncTargetKey", "").takeIf { it.isNotBlank() }
            val lastSyncedKey = root.optString("lastSyncedTargetKey", "").takeIf { it.isNotBlank() }
            val lastSyncedAt = root.optString("lastSyncedAtUtc", "").takeIf { it.isNotBlank() }
            val lastError = root.optString("lastSyncError", "").takeIf { it.isNotBlank() }

            val tracked = mutableMapOf<String, ScheduledAlarmRecord>()
            val alarmsObj = root.optJSONObject("trackedAlarms")
            var maxTrackedGeneration = 0L
            if (alarmsObj != null) {
                val keys = alarmsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val item = alarmsObj.optJSONObject(key) ?: continue
                    val eventId = item.optString("eventId", key).takeIf { it.isNotBlank() } ?: continue
                    val gen = item.optLong("alarmGeneration", 1L).coerceAtLeast(1L)
                    if (gen > maxTrackedGeneration) maxTrackedGeneration = gen
                    tracked[eventId] = ScheduledAlarmRecord(
                        eventId = eventId,
                        year = item.optInt("year", 0),
                        bandName = item.optString("bandName", ""),
                        stage = item.optString("stage", ""),
                        isSigning = item.optBoolean("isSigning", false),
                        startEpochMilli = item.optLong("startEpochMilli", 0L),
                        endEpochMilli = item.optLong("endEpochMilli", 0L),
                        triggerEpochMilli = item.optLong("triggerEpochMilli", 0L),
                        minutesBefore = item.optInt("minutesBefore", 5),
                        isExact = item.optBoolean("isExact", true),
                        packageSequence = item.optInt("packageSequence", 1),
                        alarmGeneration = gen,
                    )
                }
            }
            val storedNextGen = root.optLong("nextAlarmGeneration", maxTrackedGeneration + 1L)
            val effectiveNextGen = maxOf(storedNextGen, maxTrackedGeneration + 1L, 1L)

            AlarmSyncState(
                pendingSyncTargetKey = pendingKey,
                lastSyncedTargetKey = lastSyncedKey,
                lastSyncedAtUtc = lastSyncedAt,
                lastSyncError = lastError,
                trackedAlarms = tracked,
                nextAlarmGeneration = effectiveNextGen,
            )
        } catch (_: Exception) {
            AlarmSyncState()
        }
    }
}

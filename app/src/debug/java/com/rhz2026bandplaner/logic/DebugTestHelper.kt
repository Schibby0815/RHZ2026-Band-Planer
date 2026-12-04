package com.rhz2026bandplaner.logic

import android.content.Context
import android.content.SharedPreferences
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalBand
import java.time.Instant

object DebugTestHelper : TestEventProvider {
    private const val PREFS_NAME = "rockharz_debug_prefs"
    private const val KEY_TEST_EVENT_ID = "debug_test_event_id"
    private const val KEY_TEST_EVENT_NAME = "debug_test_event_name"
    private const val KEY_TEST_EVENT_STAGE = "debug_test_event_stage"
    private const val KEY_TEST_EVENT_START_MILLI = "debug_test_event_start_milli"
    private const val KEY_TEST_EVENT_END_MILLI = "debug_test_event_end_milli"
    private const val KEY_TEST_EVENT_TYPE = "debug_test_event_type"

    fun getDebugPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    override fun createDurableTestEvent(
        context: Context,
        id: String,
        name: String,
        stage: String,
        startTimeEpochMilli: Long,
        durationMinutes: Long,
        type: EventType,
    ): FestivalBand {
        val endTimeEpochMilli = startTimeEpochMilli + (durationMinutes * 60 * 1000L)

        getDebugPrefs(context).edit().apply {
            putString(KEY_TEST_EVENT_ID, id)
            putString(KEY_TEST_EVENT_NAME, name)
            putString(KEY_TEST_EVENT_STAGE, stage)
            putLong(KEY_TEST_EVENT_START_MILLI, startTimeEpochMilli)
            putLong(KEY_TEST_EVENT_END_MILLI, endTimeEpochMilli)
            putString(KEY_TEST_EVENT_TYPE, type.name)
            apply()
        }

        return getDurableTestEvent(context)!!
    }

    override fun getDurableTestEvent(context: Context): FestivalBand? {
        val prefs = getDebugPrefs(context)
        val id = prefs.getString(KEY_TEST_EVENT_ID, null) ?: return null
        val name = prefs.getString(KEY_TEST_EVENT_NAME, "Debug Test Band") ?: "Debug Test Band"
        val stage = prefs.getString(KEY_TEST_EVENT_STAGE, "Rock Stage") ?: "Rock Stage"
        val startMilli = prefs.getLong(KEY_TEST_EVENT_START_MILLI, 0L)
        val endMilli = prefs.getLong(KEY_TEST_EVENT_END_MILLI, 0L)
        val typeName = prefs.getString(KEY_TEST_EVENT_TYPE, EventType.BAND.name) ?: EventType.BAND.name

        if (startMilli <= 0L || endMilli <= 0L) return null

        val startLdt = Instant.ofEpochMilli(startMilli).atZone(FESTIVAL_ZONE).toLocalDateTime()
        val endLdt = Instant.ofEpochMilli(endMilli).atZone(FESTIVAL_ZONE).toLocalDateTime()
        val type = try { EventType.valueOf(typeName) } catch (_: Exception) { EventType.BAND }

        return FestivalBand(
            id = id,
            name = name,
            stage = stage,
            startTime = startLdt,
            endTime = endLdt,
            type = type,
            genre = "Debug/Test Event",
        )
    }

    override fun clearDurableTestEvents(context: Context) {
        // Zuerst ggf. aktive Alarme für das Test-Event abbrechen
        val existing = getDurableTestEvent(context)
        if (existing != null) {
            try {
                AndroidAlarmDelegate(context).cancel(existing)
            } catch (_: Exception) {
            }
        }
        getDebugPrefs(context).edit().clear().apply()
    }

    override fun getMergedBandsWithDebugEvents(context: Context, baseBands: List<FestivalBand>): List<FestivalBand> {
        val testEvent = getDurableTestEvent(context) ?: return baseBands
        return baseBands.filterNot { it.id == testEvent.id } + testEvent
    }
}

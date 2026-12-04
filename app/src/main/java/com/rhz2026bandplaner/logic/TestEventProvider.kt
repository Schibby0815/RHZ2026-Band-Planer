package com.rhz2026bandplaner.logic

import android.content.Context
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalBand

interface TestEventProvider {
    fun createDurableTestEvent(
        context: Context,
        id: String,
        name: String,
        stage: String,
        startTimeEpochMilli: Long,
        durationMinutes: Long = 30,
        type: EventType = EventType.BAND,
    ): FestivalBand

    fun getDurableTestEvent(context: Context): FestivalBand?

    fun clearDurableTestEvents(context: Context)

    fun getMergedBandsWithDebugEvents(context: Context, baseBands: List<FestivalBand>): List<FestivalBand>
}

package com.rhz2026bandplaner.logic

import android.content.Context
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalBand

object DebugTestHelper : TestEventProvider {
    override fun createDurableTestEvent(
        context: Context,
        id: String,
        name: String,
        stage: String,
        startTimeEpochMilli: Long,
        durationMinutes: Long,
        type: EventType,
    ): FestivalBand {
        throw UnsupportedOperationException("Test events are disabled in release builds.")
    }

    override fun getDurableTestEvent(context: Context): FestivalBand? = null

    override fun clearDurableTestEvents(context: Context) {}

    override fun getMergedBandsWithDebugEvents(context: Context, baseBands: List<FestivalBand>): List<FestivalBand> = baseBands
}

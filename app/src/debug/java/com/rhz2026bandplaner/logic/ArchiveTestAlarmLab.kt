package com.rhz2026bandplaner.logic

import android.content.Context
import com.rhz2026bandplaner.data.FestivalBand
import java.time.Clock

data class AlarmLabScenarioInfo(
    val id: String,
    val title: String,
    val description: String,
)

data class AlarmLabActionFeedback(
    val message: String,
    val reconciliationResult: AlarmReconciliationResult? = null,
)

/**
 * Produktiv-/Debug-No-Op-Stub: Keine Archiv-Test-Alarmdaten im regulären Debug-Build.
 */
object ArchiveTestAlarmLab {
    const val isEnabled: Boolean = false

    fun getScenarios(): List<AlarmLabScenarioInfo> = emptyList()
    fun isLabEventId(eventId: String): Boolean = false
    fun toggleLabFavorite(
        context: Context,
        eventId: String,
        year: Int,
        clock: Clock = Clock.system(FESTIVAL_ZONE),
    ): AlarmReconciliationResult? = null
    fun getMergedAlarmLabBands(context: Context, year: Int, baseBands: List<FestivalBand>): List<FestivalBand> = baseBands
    fun getLabFavoriteIds(context: Context, year: Int): Set<String> = emptySet()
    fun getLabKnownEventIds(context: Context): Set<String> = emptySet()
    fun getStatusSummary(context: Context): String = ""
    fun runScenario(
        context: Context,
        scenarioId: String,
        activeYear: Int,
        clock: Clock = Clock.system(FESTIVAL_ZONE),
    ): AlarmLabActionFeedback = AlarmLabActionFeedback("Im regulären Build deaktiviert.")
}

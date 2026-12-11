package com.rhz2026bandplaner

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.rhz2026bandplaner.data.FavoriteSaveRuntime
import com.rhz2026bandplaner.logic.reconcileAlarmsFromActivePackage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Stellt App-Alarme nach Systemereignissen über die gemeinsame gültige Datenquelle
 * (aktives Online-Paket -> Rückfallpaket -> gebündelte App-Assets) sicher und serialisiert
 * gegen gleichzeitige Favoritenänderungen wieder her.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!isSupportedAction(intent.action)) return

        val appContext = context.applicationContext ?: context
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = appContext.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)
                val coordinator = FavoriteSaveRuntime.getOrCreate(appContext, prefs)
                coordinator.runExclusiveWithFavorites {
                    reconcileAlarmsFromActivePackage(
                        context = appContext,
                        forceReschedule = true,
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED =
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"

        val SUPPORTED_ACTIONS: Set<String> = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )

        fun isSupportedAction(action: String?): Boolean {
            return action != null && action in SUPPORTED_ACTIONS
        }
    }
}

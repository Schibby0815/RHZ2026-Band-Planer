package com.rhz2026bandplaner

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.core.content.edit
import com.rhz2026bandplaner.data.FavoriteSaveCoordinator
import com.rhz2026bandplaner.data.FavoriteSaveRuntime
import com.rhz2026bandplaner.data.FestivalBand
import com.rhz2026bandplaner.data.FestivalRepositoryManager
import com.rhz2026bandplaner.data.LocalPackageStore
import com.rhz2026bandplaner.data.OnlineUpdateApplyOutcome
import com.rhz2026bandplaner.data.OnlineUpdateCheckOutcome
import com.rhz2026bandplaner.data.OnlineUpdateEnvironment
import com.rhz2026bandplaner.data.OnlineUpdateManager
import com.rhz2026bandplaner.data.OnlineUpdateSessionTracker
import com.rhz2026bandplaner.data.PendingVerifiedOnlineUpdate
import com.rhz2026bandplaner.data.ThemePreset
import com.rhz2026bandplaner.data.ThemeSelectionMode
import com.rhz2026bandplaner.data.ThemeSettingsManager
import com.rhz2026bandplaner.data.UserThemeSettings
import com.rhz2026bandplaner.logic.ArchiveTestAlarmLab
import com.rhz2026bandplaner.logic.NOTIFICATION_CHANNEL_ID
import com.rhz2026bandplaner.logic.checkExactAlarmPermission
import com.rhz2026bandplaner.logic.isNotificationChannelBlocked
import com.rhz2026bandplaner.logic.reconcileAlarmsFromActivePackage
import com.rhz2026bandplaner.ui.ArchiveTestAlarmLabDialog
import com.rhz2026bandplaner.ui.ArchiveTestScenarioDialog
import com.rhz2026bandplaner.ui.BandDetailDialog
import com.rhz2026bandplaner.ui.ChangeHistoryScreen
import com.rhz2026bandplaner.ui.FavoritesScreen
import com.rhz2026bandplaner.ui.InfoDialog
import com.rhz2026bandplaner.ui.OnlineUpdateDialog
import com.rhz2026bandplaner.ui.RunningOrderScreen
import com.rhz2026bandplaner.ui.ThemeEditorDialog
import com.rhz2026bandplaner.ui.theme.LocalExtendedFestivalColors
import com.rhz2026bandplaner.ui.theme.RockharzPlanerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ReminderStatus {
    OFF,
    NOTIFICATIONS_BLOCKED,
    CHANNEL_BLOCKED,
    EXACT_ALARM_RESTRICTED,
    ACTIVE_EXACT,
}

fun openNotificationSettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

fun openNotificationChannelSettings(context: Context) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, NOTIFICATION_CHANNEL_ID)
            }
            context.startActivity(intent)
        } else {
            openNotificationSettings(context)
        }
    } catch (e: Exception) {
        openNotificationSettings(context)
    }
}

fun openExactAlarmSettings(context: Context) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            context.startActivity(intent)
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

class MainActivity : ComponentActivity() {

    private var appNotificationsGranted by mutableStateOf(false)
    private var notificationChannelBlocked by mutableStateOf(false)
    private var exactAlarmPermissionGranted by mutableStateOf(false)

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        updatePermissionStates()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sharedPreferences = getSharedPreferences("rockharz_prefs", MODE_PRIVATE)

        updatePermissionStates()
        checkAndRequestNotificationPermission(sharedPreferences)

        setContent {
            val initialThemeLoad = remember {
                ThemeSettingsManager.loadSettings(sharedPreferences)
            }
            var themeSettings by remember { mutableStateOf(initialThemeLoad.settings) }
            var hadCorruptedThemeSettings by remember { mutableStateOf(initialThemeLoad.hadCorruptedSettings) }
            var availableThemes by remember { mutableStateOf<List<ThemePreset>>(emptyList()) }
            var activeThemeYear by remember { mutableIntStateOf(2026) }
            var activeYearThemePresetId by remember { mutableStateOf<String?>(null) }

            val systemIsDark = isSystemInDarkTheme()
            val isDarkMode = ThemeSettingsManager.isEffectiveDarkMode(themeSettings, systemIsDark)
            val activeThemePreset = remember(
                themeSettings,
                activeThemeYear,
                availableThemes,
                activeYearThemePresetId,
                hadCorruptedThemeSettings,
            ) {
                ThemeSettingsManager.resolveThemeForDisplay(
                    settings = themeSettings,
                    viewedYear = activeThemeYear,
                    availableThemes = availableThemes,
                    yearThemePresetId = activeYearThemePresetId,
                    hadCorruptedSettings = hadCorruptedThemeSettings,
                )
            }

            RockharzPlanerTheme(
                themePreset = activeThemePreset,
                darkTheme = isDarkMode,
            ) {
                RockharzApp(
                    sharedPreferences = sharedPreferences,
                    themeSettings = themeSettings,
                    isDarkMode = isDarkMode,
                    hadCorruptedThemeSettings = hadCorruptedThemeSettings,
                    onDismissCorruptedThemeBanner = { hadCorruptedThemeSettings = false },
                    onThemeContextUpdated = { year, themes, yearThemePresetId ->
                        activeThemeYear = year
                        availableThemes = themes
                        activeYearThemePresetId = yearThemePresetId
                    },
                    onThemeSettingsCommitted = { newSettings ->
                        themeSettings = newSettings
                        hadCorruptedThemeSettings = false
                    },
                    isAppNotificationGranted = { appNotificationsGranted },
                    isChannelBlocked = { notificationChannelBlocked },
                    hasExactAlarmPermission = { exactAlarmPermissionGranted },
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            openNotificationSettings(this)
                        }
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updatePermissionStates()
    }

    private fun updatePermissionStates() {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

        appNotificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                && (notificationManager?.areNotificationsEnabled() != false)
        } else {
            notificationManager?.areNotificationsEnabled() != false
        }

        notificationChannelBlocked = isNotificationChannelBlocked(this)
        exactAlarmPermissionGranted = checkExactAlarmPermission(this)
    }

    private fun checkAndRequestNotificationPermission(sharedPreferences: SharedPreferences) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasPermission = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

            val alreadyAskedBefore = sharedPreferences.getBoolean("notification_asked_once", false)

            if (!hasPermission && !alreadyAskedBefore) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                sharedPreferences.edit {
                    putBoolean("notification_asked_once", true)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RockharzApp(
    sharedPreferences: SharedPreferences,
    themeSettings: UserThemeSettings,
    isDarkMode: Boolean,
    hadCorruptedThemeSettings: Boolean,
    onDismissCorruptedThemeBanner: () -> Unit,
    onThemeContextUpdated: (Int, List<ThemePreset>, String?) -> Unit,
    onThemeSettingsCommitted: (UserThemeSettings) -> Unit,
    isAppNotificationGranted: () -> Boolean,
    isChannelBlocked: () -> Boolean,
    hasExactAlarmPermission: () -> Boolean,
    onRequestNotificationPermission: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val extColors = LocalExtendedFestivalColors.current

    var reminderMinutes by remember {
        mutableIntStateOf(sharedPreferences.getInt("reminder_minutes", 5))
    }
    var showTimeMenu by remember { mutableStateOf(false) }
    var showSignings by remember {
        mutableStateOf(sharedPreferences.getBoolean("show_signings", true))
    }
    var showThemeEditor by remember { mutableStateOf(false) }
    var selectedBandForDetail by remember { mutableStateOf<FestivalBand?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showArchiveTestScenarioDialog by remember { mutableStateOf(false) }
    var showArchiveTestAlarmLabDialog by remember { mutableStateOf(false) }
    var alarmLabStatusSummary by remember { mutableStateOf("") }
    var alarmLabLastFeedback by remember { mutableStateOf<String?>(null) }
    var storageErrorMessage by remember { mutableStateOf<String?>(null) }
    var alarmErrorMessage by remember { mutableStateOf<String?>(null) }
    var onlineUpdateBannerMessage by remember { mutableStateOf<String?>(null) }

    var activeLoadRequestId by remember { mutableLongStateOf(0L) }
    var targetSelectedYear by rememberSaveable { mutableStateOf<Int?>(null) }
    var loadResultState by remember { mutableStateOf<FestivalRepositoryManager.LoadResult?>(null) }
    var bandsState by remember { mutableStateOf<List<FestivalBand>>(emptyList()) }
    var showConflictBanner by remember { mutableStateOf(false) }

    var isCheckingOnlineUpdates by remember { mutableStateOf(false) }
    var isApplyingOnlineUpdate by remember { mutableStateOf(false) }
    var onlineApplyError by remember { mutableStateOf<String?>(null) }
    var pendingOnlineUpdate by remember { mutableStateOf<PendingVerifiedOnlineUpdate?>(null) }
    var showOnlineUpdateDialog by remember { mutableStateOf(false) }
    val onlineSessionTracker = remember { OnlineUpdateSessionTracker() }
    var onlineCheckJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var onlineStatusInfo by remember {
        mutableStateOf(
            OnlineUpdateManager.readStatusInfo(
                context = context,
                selectedYear = 2027,
                currentManifest = null,
            )
        )
    }

    val favoriteSaveCoordinator = remember(sharedPreferences) {
        FavoriteSaveRuntime.getOrCreate(
            context = context.applicationContext ?: context,
            prefs = sharedPreferences,
        )
    }

    val lastAppliedFavoriteSeqByYear = remember { mutableMapOf<Int, Long>() }

    DisposableEffect(favoriteSaveCoordinator, coroutineScope) {
        favoriteSaveCoordinator.setResultListener { result ->
            coroutineScope.launch(Dispatchers.Main) {
                val lastCommittedForYear = favoriteSaveCoordinator.lastCommittedSequence(result.year)
                val lastAppliedForYear = lastAppliedFavoriteSeqByYear[result.year] ?: 0L
                if (!FavoriteSaveCoordinator.shouldApplyResult(result, lastCommittedForYear, lastAppliedForYear)) {
                    return@launch
                }
                lastAppliedFavoriteSeqByYear[result.year] = result.sequenceNumber
                when {
                    !result.committed && !result.skippedAsStale -> {
                        storageErrorMessage = result.storageErrorMessage
                            ?: "Favorit konnte nicht gespeichert werden (Speicher gesperrt oder Schreibfehler)."
                        val displayedYear = (loadResultState as? FestivalRepositoryManager.LoadResult.Success)?.selectedYear
                        // Bei Lesefehlern (persistedFavoriteIds == null) niemals alle Favoriten leeren:
                        // stattdessen sicher auf den Zustand vor dem Antippen zurückfallen.
                        val rollbackIds = result.persistedFavoriteIds ?: result.previousVisibleFavoriteIds
                        if (displayedYear == result.year && rollbackIds != null) {
                            bandsState = bandsState.map { band ->
                                band.copy(isFavorite = band.id in rollbackIds)
                            }
                        }
                    }
                    result.committed && !result.alarmReconciled -> {
                        // Favorit wurde sicher gespeichert: kein Rollback und kein Speicherfehler,
                        // sondern getrennter Erinnerungshinweis.
                        storageErrorMessage = null
                        alarmErrorMessage = result.alarmErrorMessage
                            ?: "Favorit wurde gespeichert, aber die Erinnerung konnte nicht aktualisiert werden."
                    }
                    result.committed && result.alarmReconciled -> {
                        storageErrorMessage = null
                        alarmErrorMessage = null
                    }
                }
            }
        }
        onDispose {
            // Nur den UI-Listener lösen; der prozessweite Worker schließt ausstehende Commits
            // auch bei Rotation, Activity-Neuerstellung oder Beendigung des UI-Scopes sicher ab
            // und puffert zwischenzeitliche Fehler bis zur erneuten Listener-Bindung.
            favoriteSaveCoordinator.setResultListener(null)
        }
    }

    fun triggerOnlineUpdateCheck(isManual: Boolean, yearForCheck: Int) {
        if (isApplyingOnlineUpdate) return
        if (!isManual && isCheckingOnlineUpdates) return
        if (isManual) {
            onlineCheckJob?.cancel()
        }
        val requestId = onlineSessionTracker.beginCheck()
        isCheckingOnlineUpdates = true
        onlineApplyError = null
        onlineCheckJob = coroutineScope.launch {
            val outcome = OnlineUpdateManager.checkForUpdates(
                context = context,
                selectedYear = yearForCheck,
                isManualCheck = isManual,
            )
            // Veraltete, parallele oder überholte Prüfresultate strikt verwerfen
            if (!onlineSessionTracker.isCurrent(requestId) || isApplyingOnlineUpdate) {
                return@launch
            }
            isCheckingOnlineUpdates = false
            when (outcome) {
                is OnlineUpdateCheckOutcome.UpToDate -> {
                    onlineStatusInfo = outcome.status
                    pendingOnlineUpdate = null
                    showOnlineUpdateDialog = false
                    if (isManual) {
                        onlineUpdateBannerMessage = outcome.status.lastStatusMessage
                            ?: "Deine Festivaldaten sind auf dem neuesten Stand."
                    }
                }
                is OnlineUpdateCheckOutcome.UpdateAvailable -> {
                    onlineStatusInfo = outcome.status
                    pendingOnlineUpdate = outcome.pending
                    showOnlineUpdateDialog = true
                    onlineUpdateBannerMessage = null
                }
                is OnlineUpdateCheckOutcome.UpdateDeferred -> {
                    onlineStatusInfo = outcome.status
                    pendingOnlineUpdate = outcome.pending
                    // Bewusst NICHT erneut anzeigen, solange derselbe Stand verschoben wurde
                    showOnlineUpdateDialog = false
                }
                is OnlineUpdateCheckOutcome.Offline -> {
                    onlineStatusInfo = outcome.status
                    // Bei Offline-Folgeprüfung kein zuvor zwischengespeichertes Update irreführend weiter anbieten
                    pendingOnlineUpdate = null
                    showOnlineUpdateDialog = false
                    if (isManual) {
                        onlineUpdateBannerMessage = "Keine Internetverbindung – lokale Festivaldaten werden offline genutzt."
                    }
                }
                is OnlineUpdateCheckOutcome.Error -> {
                    onlineStatusInfo = outcome.status
                    // Bei fehlgeschlagener Folgeprüfung zuvor angebotene Updates strikt verwerfen
                    pendingOnlineUpdate = null
                    showOnlineUpdateDialog = false
                    if (isManual) {
                        onlineUpdateBannerMessage = "Update-Prüfung abgelehnt: ${outcome.message}"
                    }
                }
            }
        }
    }

    fun runSerializedAlarmReconcile(
        forceReschedule: Boolean,
        showSuccessBanner: Boolean = false,
    ) {
        coroutineScope.launch(Dispatchers.IO) {
            val reconcileRes = favoriteSaveCoordinator.runExclusiveWithFavorites {
                reconcileAlarmsFromActivePackage(
                    context = context,
                    forceReschedule = forceReschedule,
                )
            }
            val currentSuccess = loadResultState as? FestivalRepositoryManager.LoadResult.Success
            val refreshedStatus = OnlineUpdateManager.readStatusInfo(
                context = context,
                selectedYear = currentSuccess?.selectedYear ?: (targetSelectedYear ?: 2027),
                currentManifest = currentSuccess?.manifest,
                isOffline = onlineStatusInfo.isOffline,
                lastStatusMessage = onlineStatusInfo.lastStatusMessage,
            )
            withContext(Dispatchers.Main) {
                onlineStatusInfo = refreshedStatus
                if (!reconcileRes.success) {
                    alarmErrorMessage = reconcileRes.errorMessage
                        ?: "Erinnerungen konnten noch nicht vollständig aktualisiert werden."
                } else {
                    alarmErrorMessage = null
                    if (showSuccessBanner) {
                        onlineUpdateBannerMessage = reconcileRes.impactSummary.buildUserNotice()
                            ?: "Erinnerungen erfolgreich abgeglichen (${reconcileRes.scheduledCount + reconcileRes.updatedCount + reconcileRes.unchangedCount} aktiv)."
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        favoriteSaveCoordinator.awaitIdle()
        val res = FestivalRepositoryManager.loadFestivalData(context, targetYear = targetSelectedYear)
        loadResultState = res
        if (res is FestivalRepositoryManager.LoadResult.Success) {
            bandsState = res.bands
            showConflictBanner = res.hasConflicts
            targetSelectedYear = res.selectedYear
            onThemeContextUpdated(res.selectedYear, res.themes, res.selectedYearThemePresetId)
            val reconcileRes = withContext(Dispatchers.IO) {
                favoriteSaveCoordinator.runExclusiveWithFavorites {
                    reconcileAlarmsFromActivePackage(
                        context = context,
                        forceReschedule = false,
                    )
                }
            }
            if (!reconcileRes.success) {
                alarmErrorMessage = reconcileRes.errorMessage
                    ?: "Erinnerungen konnten noch nicht vollständig aktualisiert werden."
            } else {
                alarmErrorMessage = null
            }
            onlineStatusInfo = OnlineUpdateManager.readStatusInfo(
                context = context,
                selectedYear = res.selectedYear,
                currentManifest = res.manifest,
            )
            // Nicht-blockierende Hintergrundprüfung nach dem lokalen Start
            triggerOnlineUpdateCheck(
                isManual = false,
                yearForCheck = res.selectedYear,
            )
        } else {
            bandsState = emptyList()
        }
    }

    val appNotifGranted = isAppNotificationGranted()
    val channelBlocked = isChannelBlocked()
    val exactPermitted = hasExactAlarmPermission()

    val currentStatus = when {
        reminderMinutes == -1 -> ReminderStatus.OFF
        !appNotifGranted -> ReminderStatus.NOTIFICATIONS_BLOCKED
        channelBlocked -> ReminderStatus.CHANNEL_BLOCKED
        !exactPermitted -> ReminderStatus.EXACT_ALARM_RESTRICTED
        else -> ReminderStatus.ACTIVE_EXACT
    }

    LaunchedEffect(appNotifGranted, channelBlocked, exactPermitted) {
        reminderMinutes = sharedPreferences.getInt("reminder_minutes", 5)
        val currentSuccess = loadResultState as? FestivalRepositoryManager.LoadResult.Success
        if (currentSuccess != null) {
            val reconcileRes = withContext(Dispatchers.IO) {
                favoriteSaveCoordinator.runExclusiveWithFavorites {
                    reconcileAlarmsFromActivePackage(
                        context = context,
                        forceReschedule = false,
                    )
                }
            }
            onlineStatusInfo = OnlineUpdateManager.readStatusInfo(
                context = context,
                selectedYear = currentSuccess.selectedYear,
                currentManifest = currentSuccess.manifest,
                isOffline = onlineStatusInfo.isOffline,
                lastStatusMessage = onlineStatusInfo.lastStatusMessage,
            )
            alarmErrorMessage = if (!reconcileRes.success) {
                reconcileRes.errorMessage ?: "Erinnerungen konnten noch nicht vollständig aktualisiert werden."
            } else {
                null
            }
        }
    }

    val handleTimeSelection: (Int) -> Unit = { minutes ->
        reminderMinutes = minutes
        showTimeMenu = false
        if (minutes != -1 && !appNotifGranted) {
            onRequestNotificationPermission()
        }
        val currentSuccess = loadResultState as? FestivalRepositoryManager.LoadResult.Success
        coroutineScope.launch(Dispatchers.IO) {
            val saved = try {
                sharedPreferences.edit().putInt("reminder_minutes", minutes).commit()
            } catch (_: Exception) {
                false
            }
            if (!saved) {
                withContext(Dispatchers.Main) {
                    storageErrorMessage = "Erinnerungszeit konnte nicht gespeichert werden."
                }
            } else {
                val reconcileRes = try {
                    favoriteSaveCoordinator.runExclusiveWithFavorites {
                        reconcileAlarmsFromActivePackage(
                            context = context,
                            forceReschedule = false,
                        )
                    }
                } catch (_: Throwable) {
                    null
                }
                val refreshedStatus = OnlineUpdateManager.readStatusInfo(
                    context = context,
                    selectedYear = currentSuccess?.selectedYear ?: (targetSelectedYear ?: 2027),
                    currentManifest = currentSuccess?.manifest,
                    isOffline = onlineStatusInfo.isOffline,
                    lastStatusMessage = onlineStatusInfo.lastStatusMessage,
                )
                withContext(Dispatchers.Main) {
                    onlineStatusInfo = refreshedStatus
                    if (reconcileRes == null || !reconcileRes.success) {
                        alarmErrorMessage = reconcileRes?.errorMessage
                            ?: "Erinnerungen konnten noch nicht vollständig aktualisiert werden."
                    } else {
                        alarmErrorMessage = null
                    }
                }
            }
        }
    }

    val currentSuccessForTheme = loadResultState as? FestivalRepositoryManager.LoadResult.Success
    val availableThemes = currentSuccessForTheme?.themes ?: emptyList()

    val handleToggleDarkMode: () -> Unit = {
        val nextSettings = ThemeSettingsManager.toggleDarkMode(themeSettings, isDarkMode)
        coroutineScope.launch(Dispatchers.IO) {
            val saved = ThemeSettingsManager.saveSettings(
                prefs = sharedPreferences,
                settings = nextSettings,
                availableThemes = availableThemes,
                allowContrastWarnings = true,
            )
            withContext(Dispatchers.Main) {
                if (saved) {
                    onThemeSettingsCommitted(nextSettings)
                    storageErrorMessage = null
                } else {
                    storageErrorMessage = "Hell-/Dunkelmodus konnte nicht gespeichert werden."
                }
            }
        }
    }

    val tabs = listOf("Running Order", "Favoriten", "Änderungen")
    val pagerState = rememberPagerState { tabs.size }

    var showInfoDialog by remember {
        mutableStateOf(!sharedPreferences.getBoolean("first_start_done", false))
    }

    if (showInfoDialog) {
        val isCustomLowContrastActive = remember(themeSettings, availableThemes) {
            themeSettings.selectionMode == ThemeSelectionMode.CUSTOM_COLORS &&
                !ThemeSettingsManager.validateForSave(themeSettings, availableThemes).isValid
        }
        if (isCustomLowContrastActive) {
            // Bei extrem kontrastarmen eigenen Farben bleibt der Einstieg in den Theme-Editor
            // über den Info-Dialog im sicheren Standarddesign stets gut lesbar.
            RockharzPlanerTheme(
                themePreset = ThemePreset.DEFAULT_ROCKHARZ,
                darkTheme = isDarkMode,
                applySystemBars = false,
            ) {
                InfoDialog(
                    onOpenThemeEditor = {
                        showInfoDialog = false
                        sharedPreferences.edit { putBoolean("first_start_done", true) }
                        showThemeEditor = true
                    },
                    onDismiss = {
                        showInfoDialog = false
                        sharedPreferences.edit { putBoolean("first_start_done", true) }
                    },
                )
            }
        } else {
            InfoDialog(
                onOpenThemeEditor = {
                    showInfoDialog = false
                    sharedPreferences.edit { putBoolean("first_start_done", true) }
                    showThemeEditor = true
                },
                onDismiss = {
                    showInfoDialog = false
                    sharedPreferences.edit { putBoolean("first_start_done", true) }
                },
            )
        }
    }

    var yearSwitchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    val onToggleFavoriteAction: (String) -> Unit = { bandId ->
        val currentSuccess = loadResultState as? FestivalRepositoryManager.LoadResult.Success
        if (currentSuccess != null) {
            val previousFavoriteIds = bandsState.asSequence()
                .filter { it.isFavorite }
                .map { it.id }
                .toSet()
            val updatedBands = bandsState.map { band ->
                if (band.id == bandId) {
                    band.copy(isFavorite = !band.isFavorite)
                } else {
                    band
                }
            }

            // Isolierte Labor-Events im Archiv-Testmodus nur in Labor-Prefs umschalten
            if (ArchiveTestAlarmLab.isEnabled && ArchiveTestAlarmLab.isLabEventId(bandId)) {
                bandsState = updatedBands
                coroutineScope.launch(Dispatchers.IO) {
                    val res = favoriteSaveCoordinator.runExclusiveWithFavorites {
                        ArchiveTestAlarmLab.toggleLabFavorite(
                            context = context,
                            eventId = bandId,
                            year = currentSuccess.selectedYear,
                        )
                    }
                    withContext(Dispatchers.Main) {
                        alarmErrorMessage = if (res != null && !res.success) {
                            res.errorMessage ?: "Erinnerungen konnten noch nicht vollständig aktualisiert werden."
                        } else {
                            null
                        }
                    }
                }
            } else {
                val favoriteIds = updatedBands.asSequence()
                    .filter { it.isFavorite && !ArchiveTestAlarmLab.isLabEventId(it.id) }
                    .map { it.id }
                    .toSet()
                val knownEventIds = updatedBands.asSequence()
                    .filter { !ArchiveTestAlarmLab.isLabEventId(it.id) }
                    .map { it.id }
                    .toSet()

                // Optimistische UI-Aktualisierung mit strikt serialisierter IO-Persistierung
                bandsState = updatedBands
                favoriteSaveCoordinator.enqueueSave(
                    year = currentSuccess.selectedYear,
                    visibleFavoriteIds = favoriteIds,
                    knownEventIds = knownEventIds,
                    bandsSnapshot = updatedBands,
                    isArchived = currentSuccess.isArchived,
                    previousVisibleFavoriteIds = previousFavoriteIds,
                )
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 3.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    // Erste Zeile: App-Titel mittig darstellen
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "RHZ Band Planer",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }

                    // Zweite Zeile: Dropdown, Wecker, Signings, Info, Theme (Short: Hell/Dunkel, Long: Editor)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        var showYearMenu by remember { mutableStateOf(false) }
                        val currentSuccess = loadResultState as? FestivalRepositoryManager.LoadResult.Success
                        val selectedYear = currentSuccess?.selectedYear ?: 2026
                        val availableYears = currentSuccess?.availableYears ?: listOf(2026)
                        val archivedYears = currentSuccess?.archivedYears ?: setOf(2026)
                        val isArchived = currentSuccess?.isArchived ?: false

                        // 1. Dropdown zur Festivaljahresauswahl
                        Box {
                            Surface(
                                onClick = { showYearMenu = true },
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    val yearText = if (isArchived) "$selectedYear (Archiv) ▼" else "$selectedYear ▼"
                                    Text(
                                        text = yearText,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showYearMenu,
                                onDismissRequest = { showYearMenu = false },
                                containerColor = MaterialTheme.colorScheme.surface,
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Festivaljahr auswählen",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    },
                                    onClick = {},
                                    enabled = false,
                                )
                                HorizontalDivider()
                                availableYears.forEach { yr ->
                                    val isYrArchived = archivedYears.contains(yr)
                                    val itemText = if (isYrArchived) "$yr (Archiv)" else "$yr"

                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = itemText,
                                                    fontWeight = if (yr == selectedYear) FontWeight.Bold else FontWeight.Normal,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                if (yr == selectedYear) {
                                                    Text(
                                                        text = " ✓",
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            showYearMenu = false
                                            activeLoadRequestId++
                                            val requestId = activeLoadRequestId
                                            yearSwitchJob?.cancel()
                                            yearSwitchJob = coroutineScope.launch {
                                                favoriteSaveCoordinator.awaitIdle()
                                                val newRes = FestivalRepositoryManager.loadFestivalData(
                                                    context = context,
                                                    targetYear = yr,
                                                    saveSelectedYear = false,
                                                )
                                                if (requestId == activeLoadRequestId) {
                                                    if (newRes is FestivalRepositoryManager.LoadResult.Success) {
                                                        val commitSuccess = withContext(Dispatchers.IO) {
                                                            if (FestivalRepositoryManager.isLocked()) {
                                                                false
                                                            } else {
                                                                try {
                                                                    sharedPreferences.edit()
                                                                        .putInt(FestivalRepositoryManager.KEY_SELECTED_YEAR, newRes.selectedYear)
                                                                        .commit()
                                                                } catch (e: Exception) {
                                                                    e.printStackTrace()
                                                                    false
                                                                }
                                                            }
                                                        }
                                                        if (!commitSuccess) {
                                                            FestivalRepositoryManager.lockStorage("rockharz_prefs")
                                                            storageErrorMessage = "Jahresauswahl (${newRes.selectedYear}) konnte nicht dauerhaft gespeichert werden."
                                                        } else {
                                                            loadResultState = newRes
                                                            bandsState = newRes.bands
                                                            showConflictBanner = newRes.hasConflicts
                                                            targetSelectedYear = newRes.selectedYear
                                                            storageErrorMessage = null
                                                            onThemeContextUpdated(
                                                                newRes.selectedYear,
                                                                newRes.themes,
                                                                newRes.selectedYearThemePresetId,
                                                            )
                                                            onlineStatusInfo = OnlineUpdateManager.readStatusInfo(
                                                                context = context,
                                                                selectedYear = newRes.selectedYear,
                                                                currentManifest = newRes.manifest,
                                                                isOffline = onlineStatusInfo.isOffline,
                                                                lastStatusMessage = onlineStatusInfo.lastStatusMessage,
                                                            )
                                                        }
                                                    } else if (newRes is FestivalRepositoryManager.LoadResult.Error) {
                                                        storageErrorMessage = newRes.errorMessages.firstOrNull()
                                                            ?: "Fehler beim Wechseln auf Festivaljahr $yr."
                                                    }
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        // Rechter Block: Wecker, Signings, Info, Theme
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            // 2. Erinnerungs-/Wecker-Einstellungen
                            Box {
                                IconButton(onClick = { showTimeMenu = true }) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        when (currentStatus) {
                                            ReminderStatus.OFF -> Text(text = "🔇", fontSize = 18.sp)
                                            ReminderStatus.CHANNEL_BLOCKED,
                                            ReminderStatus.NOTIFICATIONS_BLOCKED -> {
                                                Text(text = "🔔", fontSize = 16.sp)
                                                Text(text = "🚫", fontSize = 12.sp)
                                            }
                                            ReminderStatus.EXACT_ALARM_RESTRICTED -> {
                                                Text(text = "⏱️", fontSize = 16.sp)
                                                Text(text = "⚠️", fontSize = 12.sp)
                                            }
                                            ReminderStatus.ACTIVE_EXACT -> Text(text = "⏱️", fontSize = 18.sp)
                                        }
                                    }
                                }
                                DropdownMenu(
                                    expanded = showTimeMenu,
                                    onDismissRequest = { showTimeMenu = false },
                                    containerColor = MaterialTheme.colorScheme.surface,
                                ) {
                                    val statusHeader = when (currentStatus) {
                                        ReminderStatus.OFF -> "Status: Wecker deaktiviert ❌"
                                        ReminderStatus.CHANNEL_BLOCKED -> "Status: Benachrichtigungskanal 'Festival Wecker' gesperrt 🚫"
                                        ReminderStatus.NOTIFICATIONS_BLOCKED -> "Status: Benachrichtigungen gesperrt 🚫"
                                        ReminderStatus.EXACT_ALARM_RESTRICTED -> "Status: Ungenauer Wecker (kann verzögert werden) ⚠️"
                                        ReminderStatus.ACTIVE_EXACT -> "Status: Exakte Erinnerungen aktiv ⏱️"
                                    }
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                statusHeader,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        },
                                        onClick = {},
                                        enabled = false,
                                    )

                                    if (currentStatus == ReminderStatus.CHANNEL_BLOCKED) {
                                        DropdownMenuItem(
                                            text = { Text("Kanal 'Festival Wecker' in Einstellungen freigeben ⚙️", color = MaterialTheme.colorScheme.onSurface) },
                                            onClick = {
                                                showTimeMenu = false
                                                openNotificationChannelSettings(context)
                                            },
                                        )
                                    }
                                    if (currentStatus == ReminderStatus.NOTIFICATIONS_BLOCKED) {
                                        DropdownMenuItem(
                                            text = { Text("Benachrichtigungen im System freigeben ⚙️", color = MaterialTheme.colorScheme.onSurface) },
                                            onClick = {
                                                showTimeMenu = false
                                                openNotificationSettings(context)
                                            },
                                        )
                                    }
                                    if (currentStatus == ReminderStatus.EXACT_ALARM_RESTRICTED) {
                                        DropdownMenuItem(
                                            text = { Text("Exakte Alarme in Einstellungen freigeben ⚙️", color = MaterialTheme.colorScheme.onSurface) },
                                            onClick = {
                                                showTimeMenu = false
                                                openExactAlarmSettings(context)
                                            },
                                        )
                                    }
                                    if (alarmErrorMessage != null || onlineStatusInfo.alarmSyncPending) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    "⚠️ Erinnerungen noch nicht vollständig abgeglichen",
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.error,
                                                )
                                            },
                                            onClick = {},
                                            enabled = false,
                                        )
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    "🔄 Erinnerungen jetzt abgleichen",
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            },
                                            onClick = {
                                                showTimeMenu = false
                                                runSerializedAlarmReconcile(
                                                    forceReschedule = true,
                                                    showSuccessBanner = true,
                                                )
                                            },
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "Wecker deaktivieren ❌ ${if (reminderMinutes == -1) "✓" else ""}",
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        },
                                        onClick = { handleTimeSelection(-1) },
                                    )
                                    HorizontalDivider()
                                    listOf(5, 10, 15, 30).forEach { mins ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    "Erinnerung: $mins Min vorher ${if (reminderMinutes == mins) "✓" else ""}",
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                            },
                                            onClick = { handleTimeSelection(mins) },
                                        )
                                    }
                                }
                            }

                            // 3. Autogrammstundenfilter
                            IconButton(onClick = {
                                showSignings = !showSignings
                                sharedPreferences.edit { putBoolean("show_signings", showSignings) }
                            }) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    if (showSignings) {
                                        Text(text = "✍️", fontSize = 18.sp)
                                    } else {
                                        Text(text = "🚫", fontSize = 12.sp)
                                        Text(text = "✍️", fontSize = 16.sp)
                                    }
                                }
                            }

                            // 4. Informationsbutton (enthält auch den Einstieg in den Theme-Editor)
                            IconButton(onClick = { showInfoDialog = true }) {
                                Text(text = "ℹ️", fontSize = 18.sp)
                            }

                            // 5. Hell-/Dunkel-Umschaltung (kurz) & Theme-Editor öffnen (lang)
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .semantics {
                                        contentDescription = "Hell-/Dunkelmodus umschalten, lang drücken für Theme-Editor"
                                    }
                                    .combinedClickable(
                                        onClick = handleToggleDarkMode,
                                        onLongClick = { showThemeEditor = true },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(text = if (isDarkMode) "☀️" else "🌙", fontSize = 18.sp)
                            }

                            // 6. Menü (Online-Update-Prüfung, Änderungen, Theme-Editor, Archiv-Testmodus)
                            Box {
                                IconButton(onClick = { showOverflowMenu = true }) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "Menü öffnen",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                                DropdownMenu(
                                    expanded = showOverflowMenu,
                                    onDismissRequest = { showOverflowMenu = false },
                                    containerColor = MaterialTheme.colorScheme.surface,
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "🔄 Nach Festival-Updates suchen",
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            triggerOnlineUpdateCheck(
                                                isManual = true,
                                                yearForCheck = selectedYear,
                                            )
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "📋 Änderungen ansehen",
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            coroutineScope.launch {
                                                pagerState.animateScrollToPage(2)
                                            }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "🎨 Design & Theme-Editor",
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            showThemeEditor = true
                                        },
                                    )
                                    if (OnlineUpdateEnvironment.isTestSimulationEnabled) {
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    "🧪 Testmodus: Update-Szenario",
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                showArchiveTestScenarioDialog = true
                                            },
                                        )
                                    }
                                    if (ArchiveTestAlarmLab.isEnabled) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    "⏱️ Testmodus: Alarm-Szenarien",
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                alarmLabStatusSummary = ArchiveTestAlarmLab.getStatusSummary(context)
                                                showArchiveTestAlarmLabDialog = true
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { paddingValues ->
        val filteredBands = remember(bandsState, showSignings) {
            if (showSignings) bandsState else bandsState.filter { it.type == com.rhz2026bandplaner.data.EventType.BAND }
        }

        Column(modifier = Modifier.padding(paddingValues)) {
            if (loadResultState is FestivalRepositoryManager.LoadResult.Error) {
                val err = loadResultState as FestivalRepositoryManager.LoadResult.Error
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "⚠️ Fehler beim Laden des Datenpakets:\n" + err.errorMessages.joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            if (onlineUpdateBannerMessage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = onlineUpdateBannerMessage ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onlineUpdateBannerMessage = null }) {
                        Text("OK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }

            if (storageErrorMessage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "⚠️ Speicherfehler: $storageErrorMessage",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { storageErrorMessage = null }) {
                        Text("OK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }

            if (alarmErrorMessage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(extColors.warningContainer)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "⚠️ Erinnerungshinweis: $alarmErrorMessage",
                        style = MaterialTheme.typography.bodySmall,
                        color = extColors.onWarningContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { alarmErrorMessage = null }) {
                        Text("OK", style = MaterialTheme.typography.labelSmall, color = extColors.onWarningContainer)
                    }
                }
            }

            if (hadCorruptedThemeSettings) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(extColors.warningContainer)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "⚠️ Beschädigte Design-Einstellungen erkannt – sicheres Standarddesign aktiv.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extColors.onWarningContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onDismissCorruptedThemeBanner) {
                        Text("OK", style = MaterialTheme.typography.labelSmall, color = extColors.onWarningContainer)
                    }
                }
            }

            if (showConflictBanner) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(extColors.warningContainer)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "ℹ️ Mehrdeutige Favoriten aus einer früheren Version (z. B. Hämatom/Dominum) wurden nicht automatisch zugeordnet. Bitte wähle deine Favoriten manuell aus.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extColors.onWarningContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { showConflictBanner = false }) {
                        Text("OK", style = MaterialTheme.typography.labelSmall, color = extColors.onWarningContainer)
                    }
                }
            }

            val currentSuccessLoad = loadResultState as? FestivalRepositoryManager.LoadResult.Success
            val isRunningOrderPublished = currentSuccessLoad?.bands?.any { it.startTime != null } == true
            if (currentSuccessLoad != null && !currentSuccessLoad.isArchived && !isRunningOrderPublished) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "ℹ️ Hinweis für ${currentSuccessLoad.selectedYear}: Running Order noch nicht veröffentlicht.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }

            if (reminderMinutes != -1) {
                if (currentStatus == ReminderStatus.CHANNEL_BLOCKED) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "⚠️ Benachrichtigungskanal 'Festival Wecker' gesperrt",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        TextButton(onClick = { openNotificationChannelSettings(context) }) {
                            Text("Freigeben", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                } else if (!appNotifGranted) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "⚠️ Benachrichtigungen gesperrt",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        TextButton(onClick = { openNotificationSettings(context) }) {
                            Text("Freigeben", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                } else if (!exactPermitted) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(extColors.warningContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "⚠️ Ungenauer Wecker (Kann verzögert werden)",
                            style = MaterialTheme.typography.bodySmall,
                            color = extColors.onWarningContainer,
                        )
                        TextButton(onClick = { openExactAlarmSettings(context) }) {
                            Text("Exakt freigeben", style = MaterialTheme.typography.labelSmall, color = extColors.onWarningContainer)
                        }
                    }
                }
            }

            PrimaryTabRow(
                selectedTabIndex = pagerState.currentPage,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        text = {
                            Text(
                                text = title,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        },
                        selected = pagerState.currentPage == index,
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(index)
                            }
                        },
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                when (page) {
                    0 -> RunningOrderScreen(
                        bands = filteredBands,
                        sharedPreferences = sharedPreferences,
                        onToggleFavorite = onToggleFavoriteAction,
                        onOpenBandDetail = { selectedBandForDetail = it },
                    )

                    1 -> FavoritesScreen(
                        bands = filteredBands,
                        allBands = bandsState,
                        sharedPreferences = sharedPreferences,
                        onEnableSignings = {
                            showSignings = true
                            coroutineScope.launch(Dispatchers.IO) {
                                sharedPreferences.edit().putBoolean("show_signings", true).commit()
                            }
                        },
                        onToggleFavorite = onToggleFavoriteAction,
                        onOpenBandDetail = { selectedBandForDetail = it },
                    )

                    2 -> {
                        val currentSuccessForHistory = loadResultState as? FestivalRepositoryManager.LoadResult.Success
                        ChangeHistoryScreen(
                            selectedYear = currentSuccessForHistory?.selectedYear ?: 2027,
                            selectedYearDataVersion = currentSuccessForHistory?.selectedYearDataVersion ?: 1,
                            selectedYearPublishedAt = currentSuccessForHistory?.selectedYearPublishedAt,
                            bandsInYear = bandsState,
                            allBandNamesById = currentSuccessForHistory?.allBandNamesById ?: emptyMap(),
                            activeChangelog = currentSuccessForHistory?.changeLog ?: emptyList(),
                            pendingUpdate = pendingOnlineUpdate,
                            statusInfo = onlineStatusInfo,
                            isCheckingUpdates = isCheckingOnlineUpdates,
                            onManualCheckClick = {
                                triggerOnlineUpdateCheck(
                                    isManual = true,
                                    yearForCheck = currentSuccessForHistory?.selectedYear ?: 2027,
                                )
                            },
                            onOpenPendingUpdateDialog = {
                                if (pendingOnlineUpdate != null) {
                                    showOnlineUpdateDialog = true
                                }
                            },
                            onToggleFavorite = onToggleFavoriteAction,
                            isArchivedYear = currentSuccessForHistory?.isArchived ?: false,
                            reminderMinutes = reminderMinutes,
                            onRetryAlarmSync = {
                                runSerializedAlarmReconcile(
                                    forceReschedule = true,
                                    showSuccessBanner = true,
                                )
                            },
                            onOpenBandDetail = { selectedBandForDetail = it },
                        )
                    }
                }
            }
        }
    }

        selectedBandForDetail?.let { chosen ->
            val liveBand = bandsState.firstOrNull { it.id == chosen.id } ?: chosen
            BandDetailDialog(
                band = liveBand,
                onDismiss = { selectedBandForDetail = null },
                onToggleFavorite = onToggleFavoriteAction,
                useActivityWindowOverlay = true,
            )
        }

        if (showThemeEditor) {
            ThemeEditorDialog(
                currentSettings = themeSettings,
                currentIsDarkMode = isDarkMode,
                viewedYear = currentSuccessForTheme?.selectedYear ?: 2026,
                yearThemePresetId = currentSuccessForTheme?.selectedYearThemePresetId,
                availableThemes = availableThemes.ifEmpty { listOf(ThemePreset.DEFAULT_ROCKHARZ) },
                onSave = { candidateSettings, allowContrastWarnings ->
                    coroutineScope.launch(Dispatchers.IO) {
                        val saved = ThemeSettingsManager.saveSettings(
                            prefs = sharedPreferences,
                            settings = candidateSettings,
                            availableThemes = availableThemes,
                            allowContrastWarnings = allowContrastWarnings,
                        )
                        withContext(Dispatchers.Main) {
                            if (saved) {
                                onThemeSettingsCommitted(candidateSettings)
                                storageErrorMessage = null
                                showThemeEditor = false
                            } else {
                                storageErrorMessage = "Design-Einstellungen konnten nicht gespeichert werden."
                            }
                        }
                    }
                },
                onRestoreYearDesign = {
                    val restoredSettings = UserThemeSettings(
                        selectionMode = ThemeSelectionMode.AUTOMATIC,
                        darkThemeMode = themeSettings.darkThemeMode,
                    )
                    coroutineScope.launch(Dispatchers.IO) {
                        val saved = ThemeSettingsManager.saveSettings(sharedPreferences, restoredSettings, availableThemes)
                        withContext(Dispatchers.Main) {
                            if (saved) {
                                onThemeSettingsCommitted(restoredSettings)
                                storageErrorMessage = null
                                showThemeEditor = false
                            } else {
                                storageErrorMessage = "Automatisches Jahresdesign konnte nicht gespeichert werden."
                            }
                        }
                    }
                },
                onDismiss = { showThemeEditor = false },
            )
        }

        val activePending = pendingOnlineUpdate
        if (showOnlineUpdateDialog && !showInfoDialog && activePending != null) {
            OnlineUpdateDialog(
                summary = activePending.summary,
                isApplying = isApplyingOnlineUpdate,
                applyError = onlineApplyError,
                onApplyNow = {
                    if (isApplyingOnlineUpdate) return@OnlineUpdateDialog
                    val confirmedPending = activePending
                    val viewedYear = (loadResultState as? FestivalRepositoryManager.LoadResult.Success)?.selectedYear ?: 2027
                    onlineCheckJob?.cancel()
                    onlineSessionTracker.invalidateInFlightChecks()
                    yearSwitchJob?.cancel()
                    activeLoadRequestId++
                    isCheckingOnlineUpdates = false
                    isApplyingOnlineUpdate = true
                    onlineApplyError = null
                    coroutineScope.launch {
                        val applyRes = OnlineUpdateManager.applyPendingUpdate(
                            context = context,
                            pending = confirmedPending,
                            selectedYear = viewedYear,
                            expectedConfirmedIndexSha256 = confirmedPending.confirmedPackageIndexSha256,
                            favoriteSaveCoordinator = favoriteSaveCoordinator,
                        )
                        when (applyRes) {
                            is OnlineUpdateApplyOutcome.Applied -> {
                                // Sicherstellen, dass exakt das bestätigte Paket aktiviert wurde und
                                // alle zwischenzeitlichen Favoriten-Commits sauber abgeschlossen sind
                                favoriteSaveCoordinator.awaitIdle()
                                val reloaded = FestivalRepositoryManager.loadFestivalData(
                                    context = context,
                                    targetYear = viewedYear,
                                    saveSelectedYear = false,
                                )
                                if (reloaded is FestivalRepositoryManager.LoadResult.Success) {
                                    loadResultState = reloaded
                                    bandsState = reloaded.bands
                                    showConflictBanner = reloaded.hasConflicts
                                    onThemeContextUpdated(
                                        reloaded.selectedYear,
                                        reloaded.themes,
                                        reloaded.selectedYearThemePresetId,
                                    )
                                }
                                onlineStatusInfo = applyRes.status
                                pendingOnlineUpdate = null
                                showOnlineUpdateDialog = false
                                onlineUpdateBannerMessage = applyRes.status.lastStatusMessage
                                alarmErrorMessage = if (!applyRes.alarmReconciled) {
                                    applyRes.alarmSyncMessage
                                        ?: "Erinnerungen konnten noch nicht vollständig aktualisiert werden."
                                } else {
                                    null
                                }
                                isApplyingOnlineUpdate = false
                            }
                            is OnlineUpdateApplyOutcome.BlockedByPhaseLock -> {
                                onlineApplyError = applyRes.message
                                isApplyingOnlineUpdate = false
                            }
                            is OnlineUpdateApplyOutcome.Failed -> {
                                onlineApplyError = applyRes.message
                                isApplyingOnlineUpdate = false
                            }
                        }
                    }
                },
                onViewChanges = {
                    showOnlineUpdateDialog = false
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(2)
                    }
                },
                onLater = {
                    OnlineUpdateManager.deferUpdate(context, activePending.summary.targetPackageSequence)
                    showOnlineUpdateDialog = false
                },
            )
        }

        if (showArchiveTestScenarioDialog && OnlineUpdateEnvironment.isTestSimulationEnabled) {
            ArchiveTestScenarioDialog(
                scenarios = OnlineUpdateEnvironment.getAvailableTestScenarios(),
                selectedScenarioId = OnlineUpdateEnvironment.getSelectedTestScenario(context),
                onSelectScenario = { scenarioId ->
                    OnlineUpdateEnvironment.setSelectedTestScenario(context, scenarioId)
                    showArchiveTestScenarioDialog = false
                    val currentSuccess = loadResultState as? FestivalRepositoryManager.LoadResult.Success
                    triggerOnlineUpdateCheck(
                        isManual = true,
                        yearForCheck = currentSuccess?.selectedYear ?: 2027,
                    )
                },
                onResetLocalOnlineData = {
                    showArchiveTestScenarioDialog = false
                    onlineCheckJob?.cancel()
                    onlineSessionTracker.invalidateInFlightChecks()
                    isCheckingOnlineUpdates = false
                    val viewedYear = (loadResultState as? FestivalRepositoryManager.LoadResult.Success)?.selectedYear ?: 2027
                    coroutineScope.launch {
                        val resetReconcile = favoriteSaveCoordinator.runExclusiveWithFavorites {
                            withContext(Dispatchers.IO) {
                                LocalPackageStore(context).clearAllLocalPackages()
                                OnlineUpdateManager.clearOnlineUpdateStateForTesting(context)
                                reconcileAlarmsFromActivePackage(
                                    context = context,
                                    forceReschedule = true,
                                )
                            }
                        }
                        val reloaded = FestivalRepositoryManager.loadFestivalData(
                            context = context,
                            targetYear = viewedYear,
                            saveSelectedYear = false,
                        )
                        if (reloaded is FestivalRepositoryManager.LoadResult.Success) {
                            loadResultState = reloaded
                            bandsState = reloaded.bands
                            onlineStatusInfo = OnlineUpdateManager.readStatusInfo(
                                context = context,
                                selectedYear = reloaded.selectedYear,
                                currentManifest = reloaded.manifest,
                                lastStatusMessage = "Auf gebündelten Test-Basisstand (v1) zurückgesetzt.",
                            )
                        }
                        alarmErrorMessage = if (!resetReconcile.success) resetReconcile.errorMessage else null
                        pendingOnlineUpdate = null
                        showOnlineUpdateDialog = false
                        onlineUpdateBannerMessage = "Lokale Online-Testdaten zurückgesetzt – Favoriten & Einstellungen erhalten."
                    }
                },
                onDismiss = { showArchiveTestScenarioDialog = false },
            )
        }

        if (showArchiveTestAlarmLabDialog && ArchiveTestAlarmLab.isEnabled) {
            ArchiveTestAlarmLabDialog(
                statusSummary = alarmLabStatusSummary,
                scenarios = ArchiveTestAlarmLab.getScenarios(),
                lastFeedback = alarmLabLastFeedback,
                onRunScenario = { scenarioId ->
                    val currentSuccess = loadResultState as? FestivalRepositoryManager.LoadResult.Success
                    val viewedYear = currentSuccess?.selectedYear ?: 2027
                    coroutineScope.launch {
                        val feedback = withContext(Dispatchers.IO) {
                            favoriteSaveCoordinator.runExclusiveWithFavorites {
                                val snapshot = FestivalRepositoryManager.loadActiveAlarmPackageSync(context)
                                val activeYear = snapshot?.activeYear ?: viewedYear
                                ArchiveTestAlarmLab.runScenario(
                                    context = context,
                                    scenarioId = scenarioId,
                                    activeYear = activeYear,
                                )
                            }
                        }
                        val reloaded = FestivalRepositoryManager.loadFestivalData(
                            context = context,
                            targetYear = viewedYear,
                            saveSelectedYear = false,
                        )
                        if (reloaded is FestivalRepositoryManager.LoadResult.Success) {
                            loadResultState = reloaded
                            bandsState = reloaded.bands
                            onlineStatusInfo = OnlineUpdateManager.readStatusInfo(
                                context = context,
                                selectedYear = reloaded.selectedYear,
                                currentManifest = reloaded.manifest,
                                isOffline = onlineStatusInfo.isOffline,
                                lastStatusMessage = onlineStatusInfo.lastStatusMessage,
                            )
                        }
                        alarmLabStatusSummary = ArchiveTestAlarmLab.getStatusSummary(context)
                        alarmLabLastFeedback = feedback.message
                        alarmErrorMessage = if (feedback.reconciliationResult?.success == false) {
                            feedback.reconciliationResult.errorMessage
                        } else {
                            null
                        }
                    }
                },
                onForceReconcile = {
                    coroutineScope.launch {
                        val reconcileRes = withContext(Dispatchers.IO) {
                            favoriteSaveCoordinator.runExclusiveWithFavorites {
                                reconcileAlarmsFromActivePackage(
                                    context = context,
                                    forceReschedule = false,
                                )
                            }
                        }
                        val currentSuccess = loadResultState as? FestivalRepositoryManager.LoadResult.Success
                        onlineStatusInfo = OnlineUpdateManager.readStatusInfo(
                            context = context,
                            selectedYear = currentSuccess?.selectedYear ?: 2027,
                            currentManifest = currentSuccess?.manifest,
                            isOffline = onlineStatusInfo.isOffline,
                            lastStatusMessage = onlineStatusInfo.lastStatusMessage,
                        )
                        alarmLabStatusSummary = ArchiveTestAlarmLab.getStatusSummary(context)
                        alarmLabLastFeedback = if (reconcileRes.success) {
                            "Abgleich OK: ${reconcileRes.scheduledCount} neu, ${reconcileRes.updatedCount} angepasst, ${reconcileRes.cancelledCount} storniert, ${reconcileRes.unchangedCount} unverändert."
                        } else {
                            reconcileRes.errorMessage ?: "Erinnerungen konnten noch nicht vollständig aktualisiert werden."
                        }
                        alarmErrorMessage = if (!reconcileRes.success) reconcileRes.errorMessage else null
                    }
                },
                onDismiss = { showArchiveTestAlarmLabDialog = false },
            )
        }
    }
}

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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.rhz2026bandplaner.data.FestivalBand
import com.rhz2026bandplaner.data.FestivalRepositoryManager
import com.rhz2026bandplaner.logic.DebugTestHelper
import com.rhz2026bandplaner.logic.NOTIFICATION_CHANNEL_ID
import com.rhz2026bandplaner.logic.checkExactAlarmPermission
import com.rhz2026bandplaner.logic.isNotificationChannelBlocked
import com.rhz2026bandplaner.logic.reconcileAlarms
import com.rhz2026bandplaner.ui.FavoritesScreen
import com.rhz2026bandplaner.ui.InfoDialog
import com.rhz2026bandplaner.ui.RunningOrderScreen
import com.rhz2026bandplaner.ui.theme.RockharzPlanerTheme
import kotlinx.coroutines.launch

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
        // Keine synchrone Alarmplanung mit null allBands auf dem UI-Thread durchführen
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sharedPreferences = getSharedPreferences("rockharz_prefs", MODE_PRIVATE)

        updatePermissionStates()
        checkAndRequestNotificationPermission(sharedPreferences)

        setContent {
            var isDarkMode by remember {
                mutableStateOf(sharedPreferences.getBoolean("is_dark_mode", true))
            }

            RockharzPlanerTheme(darkTheme = isDarkMode) {
                RockharzApp(
                    sharedPreferences = sharedPreferences,
                    isDarkMode = isDarkMode,
                    onToggleTheme = {
                        isDarkMode = !isDarkMode
                        sharedPreferences.edit(commit = true) { putBoolean("is_dark_mode", isDarkMode) }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RockharzApp(
    sharedPreferences: SharedPreferences,
    isDarkMode: Boolean,
    onToggleTheme: () -> Unit,
    isAppNotificationGranted: () -> Boolean,
    isChannelBlocked: () -> Boolean,
    hasExactAlarmPermission: () -> Boolean,
    onRequestNotificationPermission: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var reminderMinutes by remember {
        mutableIntStateOf(sharedPreferences.getInt("reminder_minutes", 5))
    }
    var showTimeMenu by remember { mutableStateOf(false) }
    var showSignings by remember {
        mutableStateOf(sharedPreferences.getBoolean("show_signings", true))
    }

    var activeLoadRequestId by remember { mutableLongStateOf(0L) }
    var targetSelectedYear by rememberSaveable { mutableStateOf<Int?>(null) }
    var loadResultState by remember { mutableStateOf<FestivalRepositoryManager.LoadResult?>(null) }
    var bandsState by remember { mutableStateOf<List<FestivalBand>>(emptyList()) }
    var showConflictBanner by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val res = FestivalRepositoryManager.loadFestivalData(context, targetYear = targetSelectedYear)
        loadResultState = res
        if (res is FestivalRepositoryManager.LoadResult.Success) {
            bandsState = res.bands
            showConflictBanner = res.hasConflicts
            targetSelectedYear = res.selectedYear
            if (!res.isArchived) {
                reconcileAlarms(context, allBands = res.bands, selectedYear = res.selectedYear)
            }
        } else {
            // Bei Lade- oder Migrationsfehlern keine Alarmplanung ausführen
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
        if (currentSuccess != null && bandsState.isNotEmpty() && !currentSuccess.isArchived) {
            reconcileAlarms(context, allBands = bandsState, selectedYear = currentSuccess.selectedYear)
        }
    }

    val handleTimeSelection: (Int) -> Unit = { minutes ->
        reminderMinutes = minutes
        sharedPreferences.edit(commit = true) { putInt("reminder_minutes", minutes) }
        if (minutes != -1 && !appNotifGranted) {
            onRequestNotificationPermission()
        }
        val currentSuccess = loadResultState as? FestivalRepositoryManager.LoadResult.Success
        if (currentSuccess != null && bandsState.isNotEmpty() && !currentSuccess.isArchived) {
            reconcileAlarms(context, allBands = bandsState, selectedYear = currentSuccess.selectedYear)
        }
        showTimeMenu = false
    }

    val tabs = listOf("Running Order", "Meine Favoriten")
    val pagerState = rememberPagerState { tabs.size }

    var showInfoDialog by remember {
        mutableStateOf(!sharedPreferences.getBoolean("first_start_done", false))
    }

    if (showInfoDialog) {
        InfoDialog {
            showInfoDialog = false
            sharedPreferences.edit { putBoolean("first_start_done", true) }
        }
    }

    var yearSwitchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    Scaffold(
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

                    // Zweite Zeile: Von links nach rechts: Dropdown, Wecker, Signings, Info, Theme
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
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Festivaljahr auswählen", fontWeight = FontWeight.Bold, fontSize = 13.sp) },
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
                                                )
                                                if (yr == selectedYear) {
                                                    Text(text = " ✓", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                        },
                                        onClick = {
                                            showYearMenu = false
                                            activeLoadRequestId++
                                            val requestId = activeLoadRequestId
                                            targetSelectedYear = yr
                                            yearSwitchJob?.cancel()
                                            yearSwitchJob = coroutineScope.launch {
                                                val newRes = FestivalRepositoryManager.loadFestivalData(context, targetYear = yr, saveSelectedYear = false)
                                                if (requestId == activeLoadRequestId) {
                                                    if (newRes is FestivalRepositoryManager.LoadResult.Success) {
                                                        val prefs = context.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)
                                                        val commitSuccess = try {
                                                            prefs.edit().putInt(FestivalRepositoryManager.KEY_SELECTED_YEAR, newRes.selectedYear).commit()
                                                        } catch (e: Exception) {
                                                            e.printStackTrace()
                                                            false
                                                        }
                                                        if (!commitSuccess) {
                                                            FestivalRepositoryManager.lockStorage("rockharz_prefs")
                                                        } else {
                                                            loadResultState = newRes
                                                            bandsState = newRes.bands
                                                            showConflictBanner = newRes.hasConflicts
                                                            targetSelectedYear = newRes.selectedYear
                                                        }
                                                    }
                                                    // Bei Ladefehlern: Bisherigen gültigen Zustand erhalten, ohne unkontrollierten erneuten Ladevorgang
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
                                ) {
                                    val statusHeader = when (currentStatus) {
                                        ReminderStatus.OFF -> "Status: Wecker deaktiviert ❌"
                                        ReminderStatus.CHANNEL_BLOCKED -> "Status: Benachrichtigungskanal 'Festival Wecker' gesperrt 🚫"
                                        ReminderStatus.NOTIFICATIONS_BLOCKED -> "Status: Benachrichtigungen gesperrt 🚫"
                                        ReminderStatus.EXACT_ALARM_RESTRICTED -> "Status: Ungenauer Wecker (kann verzögert werden) ⚠️"
                                        ReminderStatus.ACTIVE_EXACT -> "Status: Exakte Erinnerungen aktiv ⏱️"
                                    }
                                    DropdownMenuItem(
                                        text = { Text(statusHeader, fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                                        onClick = {},
                                        enabled = false,
                                    )

                                    if (currentStatus == ReminderStatus.CHANNEL_BLOCKED) {
                                        DropdownMenuItem(
                                            text = { Text("Kanal 'Festival Wecker' in Einstellungen freigeben ⚙️") },
                                            onClick = {
                                                showTimeMenu = false
                                                openNotificationChannelSettings(context)
                                            },
                                        )
                                    }
                                    if (currentStatus == ReminderStatus.NOTIFICATIONS_BLOCKED) {
                                        DropdownMenuItem(
                                            text = { Text("Benachrichtigungen im System freigeben ⚙️") },
                                            onClick = {
                                                showTimeMenu = false
                                                openNotificationSettings(context)
                                            },
                                        )
                                    }
                                    if (currentStatus == ReminderStatus.EXACT_ALARM_RESTRICTED) {
                                        DropdownMenuItem(
                                            text = { Text("Exakte Alarme in Einstellungen freigeben ⚙️") },
                                            onClick = {
                                                showTimeMenu = false
                                                openExactAlarmSettings(context)
                                            },
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Wecker deaktivieren ❌ ${if (reminderMinutes == -1) "✓" else ""}") },
                                        onClick = { handleTimeSelection(-1) },
                                    )
                                    HorizontalDivider()
                                    listOf(5, 10, 15, 30).forEach { mins ->
                                        DropdownMenuItem(
                                            text = { Text("Erinnerung: $mins Min vorher ${if (reminderMinutes == mins) "✓" else ""}") },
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

                            // 4. Informationsbutton
                            IconButton(onClick = { showInfoDialog = true }) { Text(text = "ℹ️", fontSize = 18.sp) }

                            // 5. Hell-/Dunkel-Umschaltung
                            IconButton(onClick = onToggleTheme) { Text(text = if (isDarkMode) "☀️" else "🌙", fontSize = 18.sp) }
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

            if (showConflictBanner) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.tertiaryContainer)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "ℹ️ Mehrdeutige Favoriten aus einer früheren Version (z. B. Hämatom/Dominum) wurden nicht automatisch zugeordnet. Bitte wähle deine Favoriten manuell aus.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { showConflictBanner = false }) {
                        Text("OK", style = MaterialTheme.typography.labelSmall)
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
                            Text("Freigeben", style = MaterialTheme.typography.labelSmall)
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
                            Text("Freigeben", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                } else if (!exactPermitted) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.tertiaryContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "⚠️ Ungenauer Wecker (Kann verzögert werden)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        TextButton(onClick = { openExactAlarmSettings(context) }) {
                            Text("Exakt freigeben", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            PrimaryTabRow(selectedTabIndex = pagerState.currentPage) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        text = { Text(title) },
                        selected = pagerState.currentPage == index,
                        onClick = {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(index)
                            }
                        },
                    )
                }
            }

            val onToggleFavoriteAction: (String) -> Unit = { bandId ->
                val previousBands = bandsState
                val updatedBands = bandsState.map { band ->
                    if (band.id == bandId) {
                        band.copy(isFavorite = !band.isFavorite)
                    } else {
                        band
                    }
                }
                val favoriteIds = updatedBands.asSequence()
                    .filter { it.isFavorite }
                    .map { it.id }
                    .toSet()

                val selectedYear = (loadResultState as? FestivalRepositoryManager.LoadResult.Success)?.selectedYear ?: 2026
                val commitSuccess = FestivalRepositoryManager.saveFavorites(sharedPreferences, year = selectedYear, favoriteIds = favoriteIds)

                if (!commitSuccess) {
                    // Bei SharedPreferences-Commit-Fehler: RAM-Zustand zurückrollen, um RAM/Disk-Synchronität zu bewahren
                    bandsState = previousBands
                } else {
                    bandsState = updatedBands
                    reconcileAlarms(context, allBands = updatedBands, selectedYear = selectedYear)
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
                    )

                    1 -> FavoritesScreen(
                        bands = filteredBands,
                        allBands = bandsState,
                        sharedPreferences = sharedPreferences,
                        onEnableSignings = {
                            showSignings = true
                            sharedPreferences.edit(commit = true) { putBoolean("show_signings", true) }
                        },
                        onToggleFavorite = onToggleFavoriteAction,
                    )
                }
            }
        }
    }
}

package com.rhz2026bandplaner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rhz2026bandplaner.data.*
import com.rhz2026bandplaner.ui.theme.LocalExtendedFestivalColors

/**
 * Jahresbezogene Ansicht „Änderungen“ (Phase 08).
 *
 * - Neueste Änderungen zuerst, streng ohne Duplikate.
 * - Nach Änderungskategorie (und betroffenen Favoriten) filterbar.
 * - Zeigt Datum, Bandname, bisherige & neue Werte, Quellenangabe und deutliche Favoriten-Kennzeichnung.
 * - Antippen öffnet bei vorhandenem Event das passende Bandprofil.
 * - Unterscheidet klar alle vier Status-/Zeitangaben und zeigt einen verständlichen Offline-Status.
 */
@Composable
fun ChangeHistoryScreen(
    selectedYear: Int,
    selectedYearDataVersion: Int,
    selectedYearPublishedAt: String?,
    bandsInYear: List<FestivalBand>,
    allBandNamesById: Map<String, String>,
    activeChangelog: List<ChangeLogEntry>,
    pendingUpdate: PendingVerifiedOnlineUpdate?,
    statusInfo: OnlineUpdateStatusInfo,
    isCheckingUpdates: Boolean,
    onManualCheckClick: () -> Unit,
    onOpenPendingUpdateDialog: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    isArchivedYear: Boolean = false,
    reminderMinutes: Int = 5,
    onRetryAlarmSync: () -> Unit = {},
    onOpenBandDetail: ((FestivalBand) -> Unit)? = null,
) {
    val ext = LocalExtendedFestivalColors.current
    var selectedFilter by remember { mutableStateOf(ChangeFilterCategory.ALL) }
    var selectedBandForDetail by remember { mutableStateOf<FestivalBand?>(null) }

    val favoriteEventIds = remember(bandsInYear) {
        bandsInYear.asSequence().filter { it.isFavorite }.map { it.id }.toSet()
    }

    val combinedBandNames = remember(allBandNamesById, pendingUpdate) {
        if (pendingUpdate != null) {
            allBandNamesById + pendingUpdate.summary.bandNamesById
        } else {
            allBandNamesById
        }
    }

    val allHistoryItems = remember(
        selectedYear,
        activeChangelog,
        pendingUpdate,
        bandsInYear,
        combinedBandNames,
        favoriteEventIds,
        isArchivedYear,
        reminderMinutes,
    ) {
        ChangeHistoryHelper.buildHistoryForYear(
            selectedYear = selectedYear,
            activeChangelog = activeChangelog,
            pendingChangelog = pendingUpdate?.summary?.newChangeEntries ?: emptyList(),
            bandsInYear = bandsInYear,
            allBandNamesById = combinedBandNames,
            favoriteEventIdsInYear = favoriteEventIds,
            isArchivedYear = isArchivedYear,
            reminderMinutes = reminderMinutes,
        )
    }

    val filteredItems = remember(allHistoryItems, selectedFilter) {
        allHistoryItems.filter { ChangeHistoryHelper.matchesFilter(it, selectedFilter) }
    }

    if (onOpenBandDetail == null) {
        selectedBandForDetail?.let { chosen ->
            val freshBand = bandsInYear.firstOrNull { it.id == chosen.id } ?: chosen
            BandDetailDialog(
                band = freshBand,
                onDismiss = { selectedBandForDetail = null },
                onToggleFavorite = onToggleFavorite,
            )
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValues(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 1. Status- und Zeitstempel-Übersichtskarte (alle 4 geforderten Angaben klar getrennt)
        item(key = "status_card") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Datenstand ROCKHARZ $selectedYear",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text(
                                text = "v$selectedYearDataVersion · Paket #${statusInfo.activePackageSequence}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }

                    HorizontalDivider()

                    StatusTimestampRow(
                        label = "Aktuell verwendete Datenversion:",
                        value = buildString {
                            append("v$selectedYearDataVersion (Paket #${statusInfo.activePackageSequence})")
                            append(
                                when {
                                    statusInfo.isFallbackActive -> " · Lokaler Rückfall"
                                    statusInfo.isUsingLocalOnlinePackage -> " · Online übernommen"
                                    else -> " · App-Basisstand"
                                }
                            )
                        },
                    )
                    StatusTimestampRow(
                        label = "Letzte erfolgreiche Online-Prüfung:",
                        value = ChangeHistoryHelper.formatGermanTimestamp(statusInfo.lastSuccessfulCheckUtc),
                    )
                    StatusTimestampRow(
                        label = "Letzte veröffentlichte Datenänderung:",
                        value = ChangeHistoryHelper.formatGermanTimestamp(
                            statusInfo.lastPublishedChangeUtc ?: selectedYearPublishedAt
                        ),
                    )
                    StatusTimestampRow(
                        label = "Letzte lokale Datenübernahme:",
                        value = ChangeHistoryHelper.formatGermanTimestamp(statusInfo.lastLocalAdoptionUtc),
                    )

                    if (statusInfo.isFallbackActive && !statusInfo.fallbackMessage.isNullOrBlank()) {
                        Surface(
                            color = ext.warningContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "⚠️ ${statusInfo.fallbackMessage}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.onWarningContainer,
                                modifier = Modifier.padding(8.dp),
                            )
                        }
                    }

                    if (statusInfo.alarmSyncPending || !statusInfo.alarmSyncError.isNullOrBlank()) {
                        Surface(
                            color = ext.warningContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "⏱️ ${statusInfo.alarmSyncError ?: "Erinnerungen konnten noch nicht vollständig aktualisiert werden."}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.onWarningContainer,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = onRetryAlarmSync) {
                                    Text(
                                        text = "Jetzt abgleichen",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ext.onWarningContainer,
                                    )
                                }
                            }
                        }
                    }

                    if (statusInfo.isOffline) {
                        Surface(
                            color = ext.warningContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "📡 Offline – keine Internetverbindung. Alle lokal gespeicherten Festivaldaten stehen weiterhin vollständig zur Verfügung.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.onWarningContainer,
                                modifier = Modifier.padding(8.dp),
                            )
                        }
                    } else if (!statusInfo.lastStatusMessage.isNullOrBlank()) {
                        Text(
                            text = statusInfo.lastStatusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onManualCheckClick,
                            enabled = !isCheckingUpdates,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (isCheckingUpdates) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Prüfe…")
                            } else {
                                Text("Nach Updates suchen")
                            }
                        }

                        if (pendingUpdate != null) {
                            Button(
                                onClick = onOpenPendingUpdateDialog,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Update ansehen")
                            }
                        }
                    }
                }
            }
        }

        // 2. Hinweisbanner bei noch nicht übernommenem geprüftem Update
        if (pendingUpdate != null) {
            item(key = "pending_banner") {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "🆕 Geprüftes Update verfügbar (Paket #${pendingUpdate.summary.targetPackageSequence})",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = "Noch nicht übernommene Änderungen sind unten als „Vorschau“ markiert. Tippe auf „Update ansehen“, um die Daten zu übernehmen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }

        // 3. Kategorie-Filterleiste
        item(key = "filter_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChangeFilterCategory.entries.forEach { category ->
                    val count = allHistoryItems.count { ChangeHistoryHelper.matchesFilter(it, category) }
                    FilterChip(
                        selected = selectedFilter == category,
                        onClick = { selectedFilter = category },
                        label = {
                            Text(
                                text = "${category.label} ($count)",
                                maxLines = 1,
                            )
                        },
                    )
                }
            }
        }

        // 4. Änderungskarten oder Leerzustand
        if (filteredItems.isEmpty()) {
            item(key = "empty_state") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (allHistoryItems.isEmpty()) {
                                "Keine Änderungen für ROCKHARZ $selectedYear protokolliert."
                            } else {
                                "Keine Änderungen in der Kategorie „${selectedFilter.label}“."
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Neue Bands, Absagen, Ersatzbands, Zeit- oder Bühnenänderungen sowie Programmstatus-Updates erscheinen hier chronologisch mit den neuesten Einträgen zuerst.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(
                items = filteredItems,
                key = { it.entry.changeId },
            ) { item ->
                ChangeHistoryCard(
                    item = item,
                    onClick = {
                        if (item.targetEvent != null) {
                            if (onOpenBandDetail != null) {
                                onOpenBandDetail(item.targetEvent)
                            } else {
                                selectedBandForDetail = item.targetEvent
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun StatusTimestampRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ChangeHistoryCard(
    item: DisplayChangeHistoryItem,
    onClick: () -> Unit,
) {
    val ext = LocalExtendedFestivalColors.current
    val isCancelled = item.entry.type == ChangeType.BAND_CANCELLED || item.entry.type == ChangeType.CANCELLED_SIGNING
    val clickableMod = if (item.targetEvent != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(clickableMod),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = when {
            item.isFavoriteAffected -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
            isCancelled -> BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
            else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        },
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Kopfzeile: Kategorie-Badge, Favoriten-Badge, Vorschau-Badge & Datum
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        color = if (isCancelled) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        shape = MaterialTheme.shapes.extraSmall,
                    ) {
                        Text(
                            text = item.categoryLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isCancelled) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }

                    if (item.isPendingPreview) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.extraSmall,
                        ) {
                            Text(
                                text = "Vorschau",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                Text(
                    text = item.formattedDate,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Bandname + Favoriten-Kennzeichnung
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.bandName,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (item.isFavoriteAffected) {
                    Surface(
                        color = ext.warningContainer,
                        shape = MaterialTheme.shapes.extraSmall,
                    ) {
                        Text(
                            text = "⭐ Dein Favorit",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ext.onWarningContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            // Bisher vs. Neu Gegenüberstellung
            if (item.oldValueDisplay != null || item.newValueDisplay != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (item.oldValueDisplay != null) {
                            Text(
                                text = "Bisher: ${item.oldValueDisplay}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (item.newValueDisplay != null) {
                            Text(
                                text = "Neu: ${item.newValueDisplay}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            if (!item.alarmStatusNote.isNullOrBlank()) {
                Surface(
                    color = ext.warningContainer.copy(alpha = 0.7f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "⏱️ ${item.alarmStatusNote}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = ext.onWarningContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }

            // Quelle & Profil-Link-Hinweis
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Quelle: ${item.sourceLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (item.targetEvent != null) {
                    Text(
                        text = "Bandprofil →",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

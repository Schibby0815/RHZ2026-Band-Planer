package com.rhz2026bandplaner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.rhz2026bandplaner.data.ChangeHistoryHelper
import com.rhz2026bandplaner.data.OnlineUpdateSummary
import com.rhz2026bandplaner.ui.theme.LocalExtendedFestivalColors

/**
 * Nutzerbestätigter Update-Dialog im aktiven App-Design (Phase 08).
 *
 * Zeigt alle Änderungen strukturiert an, warnt bei betroffenen eigenen Favoriten
 * und bietet exakt die drei Aktionen: „Jetzt aktualisieren“, „Änderungen ansehen“ und „Später“.
 */
@Composable
fun OnlineUpdateDialog(
    summary: OnlineUpdateSummary,
    isApplying: Boolean,
    applyError: String?,
    onApplyNow: () -> Unit,
    onViewChanges: () -> Unit,
    onLater: () -> Unit,
) {
    val ext = LocalExtendedFestivalColors.current

    Dialog(onDismissRequest = { if (!isApplying) onLater() }) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Festival-Update verfügbar",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )

                if (summary.isTestFeedData) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            text = "Testmodus (RHZ Archiv-Test) · Signiertes Testpaket #${summary.targetPackageSequence}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                } else {
                    Text(
                        text = "Veröffentlicht: ${ChangeHistoryHelper.formatGermanTimestamp(summary.publishedAtUtc)} · Paket #${summary.targetPackageSequence}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                HorizontalDivider()

                // Änderungsübersicht
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    UpdateMetricRow("Neue Bands", summary.newBandsCount)
                    UpdateMetricRow("Abgesagte Bands", summary.cancelledBandsCount)
                    UpdateMetricRow("Bestätigte Ersatzbands", summary.replacementBandsCount)
                    UpdateMetricRow("Änderungen an Tag, Uhrzeit & Bühne", summary.scheduleChangesCount)
                    UpdateMetricRow("Neue / geänderte Autogrammstunden", summary.signingChangesCount)
                    if (summary.festivalMetaChangesCount > 0) {
                        UpdateMetricRow("Festivaldaten / Programmstatus", summary.festivalMetaChangesCount)
                    }
                }

                // Hervorgehobener Hinweis, falls eigene Favoriten betroffen sind
                if (summary.affectedFavoriteBandNames.isNotEmpty()) {
                    Surface(
                        color = ext.warningContainer,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "⭐ Eigene Favoriten betroffen (${summary.affectedFavoriteBandNames.size})",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = ext.onWarningContainer,
                            )
                            Text(
                                text = summary.affectedFavoriteBandNames.joinToString(", "),
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.onWarningContainer,
                            )
                            Text(
                                text = "Deine Favoriten bleiben erhalten. Abgesagte Bands werden markiert und nicht automatisch auf Ersatzbands übertragen.",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.onWarningContainer.copy(alpha = 0.9f),
                            )
                            summary.affectedFavoriteAlarmNotes.forEach { note ->
                                Text(
                                    text = "⏱️ $note",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ext.onWarningContainer,
                                )
                            }
                        }
                    }
                }

                if (!summary.isActivationAllowedByBuild) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "ℹ️ Hinweis: Die produktive Online-Datenübernahme ist bis zum Abschluss der Sicherheits-, Kompatibilitäts- und Beta-Freigabeprüfungen gesperrt.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                if (applyError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "⚠️ $applyError",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                HorizontalDivider()

                // Schaltflächen: Jetzt aktualisieren / Änderungen ansehen / Später
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onApplyNow,
                        enabled = !isApplying && summary.isActivationAllowedByBuild,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (isApplying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Wird geprüft & übernommen…", fontWeight = FontWeight.Bold)
                        } else {
                            Text("Jetzt aktualisieren", fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedButton(
                        onClick = onViewChanges,
                        enabled = !isApplying,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Änderungen ansehen", fontWeight = FontWeight.SemiBold)
                    }

                    TextButton(
                        onClick = onLater,
                        enabled = !isApplying,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Später")
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateMetricRow(label: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Surface(
            color = if (count > 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.small,
        ) {
            Text(
                text = count.toString(),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge,
                color = if (count > 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
    }
}

/**
 * Nur in `RHZ Archiv-Test` verfügbar: Ermöglicht das gezielte Umschalten zwischen
 * signierten Online-Testpaket-Szenarien für die manuelle Abnahme.
 */
@Composable
fun ArchiveTestScenarioDialog(
    scenarios: List<Pair<String, String>>,
    selectedScenarioId: String,
    onSelectScenario: (String) -> Unit,
    onResetLocalOnlineData: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text("RHZ Archiv-Test · Online-Szenario", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Wähle ein simuliertes, signiertes Testpaket-Szenario. Nach Auswahl wird sofort geprüft.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                scenarios.forEach { (id, label) ->
                    val isSelected = id == selectedScenarioId
                    Surface(
                        onClick = { onSelectScenario(id) },
                        shape = MaterialTheme.shapes.small,
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            if (isSelected) {
                                Text(" ✓", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                HorizontalDivider()
                OutlinedButton(
                    onClick = onResetLocalOnlineData,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Auf Basisstand (v1) zurücksetzen")
                }
                Text(
                    text = "Setzt nur lokal übernommene Testpakete zurück; deine Favoriten und Einstellungen bleiben erhalten.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Schließen")
            }
        },
    )
}

/**
 * Nur in `RHZ Archiv-Test` verfügbar: Isoliertes Alarm-Testlabor mit kurzen, real prüfbaren
 * Systemalarmen ohne Beeinträchtigung echter Favoriten oder bereits übernommener Online-Testpakete.
 */
@Composable
fun ArchiveTestAlarmLabDialog(
    statusSummary: String,
    scenarios: List<com.rhz2026bandplaner.logic.AlarmLabScenarioInfo>,
    lastFeedback: String?,
    onRunScenario: (String) -> Unit,
    onForceReconcile: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text("RHZ Archiv-Test · Alarm-Szenarien", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = statusSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp),
                    )
                }

                if (!lastFeedback.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = lastFeedback,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                scenarios.forEach { scenario ->
                    Surface(
                        onClick = { onRunScenario(scenario.id) },
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = scenario.title,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = scenario.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            )
                        }
                    }
                }

                HorizontalDivider()
                OutlinedButton(
                    onClick = onForceReconcile,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Idempotenten Alarmabgleich jetzt ausführen")
                }
                Text(
                    text = "Alle Labor-Events liegen getrennt von deinen echten Favoriten und übernommenen Testpaketen.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Schließen")
            }
        },
    )
}

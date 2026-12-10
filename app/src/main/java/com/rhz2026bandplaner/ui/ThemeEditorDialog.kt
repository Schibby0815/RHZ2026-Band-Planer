package com.rhz2026bandplaner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.activity.compose.BackHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rhz2026bandplaner.data.ColorSet
import com.rhz2026bandplaner.data.ThemePreset
import com.rhz2026bandplaner.data.ThemeSelectionMode
import com.rhz2026bandplaner.data.ThemeSettingsManager
import com.rhz2026bandplaner.data.ThemeValidator
import com.rhz2026bandplaner.data.UserThemeSettings
import com.rhz2026bandplaner.ui.theme.LocalExtendedFestivalColors
import com.rhz2026bandplaner.ui.theme.RockharzPlanerTheme
import com.rhz2026bandplaner.ui.theme.parseHexColorOrFallback
import java.util.Locale

private enum class ColorRoleField(val label: String) {
    BACKGROUND("Hintergrund"),
    SURFACE("Kartenhintergrund"),
    PRIMARY_TEXT("Primäre Textfarbe"),
    SECONDARY_TEXT("Sekundäre Textfarbe"),
    ACCENT("Akzentfarbe"),
    WARNING("Warnfarbe"),
    ERROR("Fehlerfarbe"),
}

private fun ColorSet.getHex(field: ColorRoleField): String = when (field) {
    ColorRoleField.BACKGROUND -> background
    ColorRoleField.SURFACE -> surface
    ColorRoleField.PRIMARY_TEXT -> primaryText
    ColorRoleField.SECONDARY_TEXT -> secondaryText
    ColorRoleField.ACCENT -> accent
    ColorRoleField.WARNING -> warning
    ColorRoleField.ERROR -> error
}

private fun ColorSet.withHex(field: ColorRoleField, hex: String): ColorSet = when (field) {
    ColorRoleField.BACKGROUND -> copy(background = hex)
    ColorRoleField.SURFACE -> copy(surface = hex)
    ColorRoleField.PRIMARY_TEXT -> copy(primaryText = hex)
    ColorRoleField.SECONDARY_TEXT -> copy(secondaryText = hex)
    ColorRoleField.ACCENT -> copy(accent = hex)
    ColorRoleField.WARNING -> copy(warning = hex)
    ColorRoleField.ERROR -> copy(error = hex)
}

private fun hexToHsv(hex: String): FloatArray {
    val hsv = FloatArray(3)
    val color = parseHexColorOrFallback(hex, Color(0xFF1B5E20))
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    return hsv
}

private fun hsvToHex(hue: Float, saturation: Float, value: Float): String {
    val argb = android.graphics.Color.HSVToColor(
        floatArrayOf(
            hue.coerceIn(0f, 360f),
            saturation.coerceIn(0f, 1f),
            value.coerceIn(0f, 1f),
        ),
    )
    return String.format(Locale.US, "#%06X", 0xFFFFFF and argb)
}

private val QuickColorSwatches = listOf(
    "#FFFFFF", "#F4F6F4", "#FBF3EE", "#F5F2E4", "#ECF3F5", "#EDF1F6", "#F4EFFA",
    "#121812", "#1A0403", "#0A1606", "#07161C", "#0E141B", "#140E1D", "#1E261E",
    "#1A241A", "#E8F0E8", "#F7DFC9", "#F5EED2", "#EAE5D9", "#4A5D4A", "#A0B2A0",
    "#1B5E20", "#66BB6A", "#8E0000", "#FAAF73", "#005F73", "#FFC672", "#BF360C",
    "#FF8A50", "#145388", "#64B5F6", "#6A1B9A", "#CE93D8", "#9A4D00", "#FFB74D",
    "#B71C1C", "#FF5252",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ThemeEditorDialog(
    currentSettings: UserThemeSettings,
    currentIsDarkMode: Boolean,
    viewedYear: Int,
    yearThemePresetId: String?,
    availableThemes: List<ThemePreset>,
    onSave: (UserThemeSettings) -> Unit,
    onRestoreYearDesign: () -> Unit,
    onDismiss: () -> Unit,
) {
    val initialActiveTheme = remember(currentSettings, viewedYear, availableThemes, yearThemePresetId) {
        ThemeSettingsManager.resolveThemeForDisplay(
            settings = currentSettings,
            viewedYear = viewedYear,
            availableThemes = availableThemes,
            yearThemePresetId = yearThemePresetId,
        )
    }

    var draftMode by remember { mutableStateOf(currentSettings.selectionMode) }
    var draftPresetId by remember {
        mutableStateOf(
            currentSettings.manualPresetId
                ?: initialActiveTheme.themeId.takeIf { id -> availableThemes.any { it.themeId == id } }
                ?: availableThemes.firstOrNull()?.themeId
                ?: ThemePreset.DEFAULT_ROCKHARZ.themeId,
        )
    }
    var draftCustomLight by remember {
        mutableStateOf(currentSettings.customLightColors ?: initialActiveTheme.lightColors)
    }
    var draftCustomDark by remember {
        mutableStateOf(currentSettings.customDarkColors ?: initialActiveTheme.darkColors)
    }

    var editingDarkPalette by remember { mutableStateOf(currentIsDarkMode) }
    var selectedColorField by remember { mutableStateOf(ColorRoleField.ACCENT) }

    val selectedManualPreset = remember(draftPresetId, availableThemes, currentSettings) {
        availableThemes.firstOrNull { it.themeId == draftPresetId }
            ?: currentSettings.manualPresetSnapshot?.takeIf { it.themeId == draftPresetId }
            ?: availableThemes.firstOrNull()
            ?: ThemePreset.DEFAULT_ROCKHARZ
    }

    val draftSettings = remember(draftMode, draftPresetId, selectedManualPreset, draftCustomLight, draftCustomDark, currentSettings.darkThemeMode) {
        when (draftMode) {
            ThemeSelectionMode.AUTOMATIC -> UserThemeSettings(
                selectionMode = ThemeSelectionMode.AUTOMATIC,
                darkThemeMode = currentSettings.darkThemeMode,
            )
            ThemeSelectionMode.MANUAL_PRESET -> UserThemeSettings(
                selectionMode = ThemeSelectionMode.MANUAL_PRESET,
                manualPresetId = selectedManualPreset.themeId,
                manualPresetSnapshot = selectedManualPreset,
                darkThemeMode = currentSettings.darkThemeMode,
            )
            ThemeSelectionMode.CUSTOM_COLORS -> UserThemeSettings(
                selectionMode = ThemeSelectionMode.CUSTOM_COLORS,
                customLightColors = draftCustomLight,
                customDarkColors = draftCustomDark,
                darkThemeMode = currentSettings.darkThemeMode,
            )
        }
    }

    val saveValidation = remember(draftSettings, availableThemes) {
        ThemeSettingsManager.validateForSave(draftSettings, availableThemes)
    }

    val automaticYearTheme = remember(viewedYear, availableThemes, yearThemePresetId) {
        ThemeValidator.resolveActiveTheme(
            settings = UserThemeSettings(selectionMode = ThemeSelectionMode.AUTOMATIC),
            viewedYear = viewedYear,
            availableThemes = availableThemes,
            defaultTheme = ThemePreset.DEFAULT_ROCKHARZ,
            yearThemePresetId = yearThemePresetId,
        )
    }

    val previewThemePreset = remember(draftMode, automaticYearTheme, selectedManualPreset, draftCustomLight, draftCustomDark) {
        when (draftMode) {
            ThemeSelectionMode.AUTOMATIC -> automaticYearTheme
            ThemeSelectionMode.MANUAL_PRESET -> selectedManualPreset
            ThemeSelectionMode.CUSTOM_COLORS -> ThemePreset(
                themeId = "theme_custom_preview",
                name = "Eigene Farben",
                festivalYearRef = null,
                lightColors = draftCustomLight,
                darkColors = draftCustomDark,
            )
        }
    }

    BackHandler(onBack = onDismiss)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "Design & Theme-Editor",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Abbrechen",
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        navigationIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding(),
                    ) {
                        HorizontalDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Abbrechen")
                            }
                            Button(
                                onClick = { onSave(draftSettings) },
                                enabled = saveValidation.isValid,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Speichern")
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                    // 1. Live-Vorschau mit eigener Theme-Kapselung (Editor bleibt immer lesbar)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Live-Vorschau",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !editingDarkPalette,
                                    onClick = { editingDarkPalette = false },
                                    label = { Text("☀️ Hell", fontSize = 12.sp) },
                                )
                                FilterChip(
                                    selected = editingDarkPalette,
                                    onClick = { editingDarkPalette = true },
                                    label = { Text("🌙 Dunkel", fontSize = 12.sp) },
                                )
                            }
                        }

                        ThemeLivePreviewCard(
                            previewPreset = previewThemePreset,
                            darkTheme = editingDarkPalette,
                        )
                    }

                    // 2. Modus-Auswahl
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Design-Modus",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            FilterChip(
                                selected = draftMode == ThemeSelectionMode.AUTOMATIC,
                                onClick = { draftMode = ThemeSelectionMode.AUTOMATIC },
                                label = { Text("Jahresdesign automatisch") },
                            )
                            FilterChip(
                                selected = draftMode == ThemeSelectionMode.MANUAL_PRESET,
                                onClick = { draftMode = ThemeSelectionMode.MANUAL_PRESET },
                                label = { Text("Vorgefertigte Designs") },
                            )
                            FilterChip(
                                selected = draftMode == ThemeSelectionMode.CUSTOM_COLORS,
                                onClick = { draftMode = ThemeSelectionMode.CUSTOM_COLORS },
                                label = { Text("Eigene Farben") },
                            )
                        }
                    }

                    // 3. Modus-spezifischer Inhalt
                    when (draftMode) {
                        ThemeSelectionMode.AUTOMATIC -> {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "Automatisches Jahresdesign aktiv",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = "Das angezeigte Festivaljahr bestimmt das Design automatisch. Beim Wechsel des Festivaljahres wird das Design sofort aktualisiert.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Aktuelles Jahr $viewedYear → ${automaticYearTheme.name}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    PresetPaletteDotsRow(
                                        lightColors = automaticYearTheme.lightColors,
                                        darkColors = automaticYearTheme.darkColors,
                                    )
                                }
                            }
                        }

                        ThemeSelectionMode.MANUAL_PRESET -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Preset global auswählen (bleibt beim Jahreswechsel aktiv):",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                availableThemes.forEach { preset ->
                                    val isSelected = preset.themeId == draftPresetId
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { draftPresetId = preset.themeId },
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isSelected) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surface
                                            },
                                        ),
                                        border = if (isSelected) {
                                            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                        } else {
                                            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                        },
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = preset.name,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isSelected) {
                                                        MaterialTheme.colorScheme.onSecondaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                )
                                                val badgeText = if (preset.festivalYearRef != null) {
                                                    "Jahr ${preset.festivalYearRef}"
                                                } else {
                                                    "Preset"
                                                }
                                                Text(
                                                    text = if (isSelected) "✓ $badgeText" else badgeText,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                            PresetPaletteDotsRow(
                                                lightColors = preset.lightColors,
                                                darkColors = preset.darkColors,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        ThemeSelectionMode.CUSTOM_COLORS -> {
                            val activeEditPalette = if (editingDarkPalette) draftCustomDark else draftCustomLight
                            val updateActivePalette: (ColorSet) -> Unit = { updated ->
                                if (editingDarkPalette) {
                                    draftCustomDark = updated
                                } else {
                                    draftCustomLight = updated
                                }
                            }

                            CustomColorEditorSection(
                                palette = activeEditPalette,
                                isDarkPalette = editingDarkPalette,
                                selectedField = selectedColorField,
                                onSelectField = { selectedColorField = it },
                                onPaletteChange = updateActivePalette,
                                onLoadFromPreset = { basePreset ->
                                    draftCustomLight = basePreset.lightColors
                                    draftCustomDark = basePreset.darkColors
                                },
                                availableThemes = availableThemes,
                                validation = saveValidation,
                            )
                        }
                    }

                    // 4. Validierungs-Hinweis (auch außerhalb von Eigene Farben sichtbar, falls Fehler bestehen)
                    if (!saveValidation.isValid && draftMode != ThemeSelectionMode.CUSTOM_COLORS) {
                        ValidationFeedbackCard(validation = saveValidation)
                    }

                    // 5. Jahresdesign wiederherstellen
                    OutlinedButton(
                        onClick = onRestoreYearDesign,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Jahresdesign wiederherstellen")
                    }
                }
            }
        }

@Composable
private fun PresetPaletteDotsRow(
    lightColors: ColorSet,
    darkColors: ColorSet,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PaletteDotGroup(label = "☀️", colors = lightColors)
        PaletteDotGroup(label = "🌙", colors = darkColors)
    }
}

@Composable
private fun PaletteDotGroup(label: String, colors: ColorSet) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = label, fontSize = 12.sp)
        listOf(
            colors.background,
            colors.surface,
            colors.accent,
            colors.warning,
            colors.error,
        ).forEach { hex ->
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(parseHexColorOrFallback(hex, Color.Gray))
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
            )
        }
    }
}

@Composable
private fun ThemeLivePreviewCard(
    previewPreset: ThemePreset,
    darkTheme: Boolean,
) {
    RockharzPlanerTheme(
        themePreset = previewPreset,
        darkTheme = darkTheme,
        applySystemBars = false,
    ) {
        val ext = LocalExtendedFestivalColors.current
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Tagesüberschrift
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Donnerstag, 02. Juli",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Text(
                        text = "🎸 2  ▼",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }

                // Bandkarte mit Favoritenherz
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Arch Enemy",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Dark Stage • Melodic Death Metal",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = "21:00 - 22:00",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Favorit",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // Warnmeldung
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(ext.warningContainer)
                        .border(1.dp, ext.warning.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "⚠️ Warnmeldung: Überschneidung mit Autogrammstunde",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.onWarningContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomColorEditorSection(
    palette: ColorSet,
    isDarkPalette: Boolean,
    selectedField: ColorRoleField,
    onSelectField: (ColorRoleField) -> Unit,
    onPaletteChange: (ColorSet) -> Unit,
    onLoadFromPreset: (ThemePreset) -> Unit,
    availableThemes: List<ThemePreset>,
    validation: ThemeSettingsManager.SaveValidationResult,
) {
    val currentHex = palette.getHex(selectedField)
    val initialHsv = remember(selectedField, isDarkPalette, currentHex) { hexToHsv(currentHex) }

    var hue by remember(selectedField, isDarkPalette) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(selectedField, isDarkPalette) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(selectedField, isDarkPalette) { mutableFloatStateOf(initialHsv[2]) }
    var hexInputText by remember(selectedField, isDarkPalette, currentHex) { mutableStateOf(currentHex) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = if (isDarkPalette) {
                "Eigene Farben – 🌙 Dunkelmodus bearbeiten"
            } else {
                "Eigene Farben – ☀️ Hellmodus bearbeiten"
            },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )

        // Basis-Vorlage zum Starten übernehmen
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Vorlage:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            availableThemes.forEach { preset ->
                TextButton(onClick = { onLoadFromPreset(preset) }) {
                    Text(preset.name.substringBefore(" –"), fontSize = 11.sp)
                }
            }
        }

        // 7 Farbrollen-Auswahl
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                ColorRoleField.entries.forEach { field ->
                    val hex = palette.getHex(field)
                    val isSelected = field == selectedField
                    val isHexValid = ThemeValidator.isValidHexColor(hex)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                            )
                            .clickable { onSelectField(field) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColorOrFallback(hex, Color.Magenta))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                            )
                            Text(
                                text = field.label,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                fontSize = 14.sp,
                            )
                        }
                        Text(
                            text = if (isHexValid) hex.uppercase(Locale.US) else "$hex (!)",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isHexValid) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                        )
                    }
                }
            }
        }

        // Visueller Farbwähler + HEX-Eingabe für das ausgewählte Feld
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Farbwähler: ${selectedField.label}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(parseHexColorOrFallback(currentHex, Color.Gray))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)),
                    )
                }

                // Farbton (Hue) Regler mit Regenbogen-Vorschau
                Text("Farbton", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Red,
                                    Color.Yellow,
                                    Color.Green,
                                    Color.Cyan,
                                    Color.Blue,
                                    Color.Magenta,
                                    Color.Red,
                                ),
                            ),
                        ),
                )
                Slider(
                    value = hue,
                    onValueChange = { newHue ->
                        hue = newHue
                        val newHex = hsvToHex(hue, saturation, value)
                        hexInputText = newHex
                        onPaletteChange(palette.withHex(selectedField, newHex))
                    },
                    valueRange = 0f..360f,
                )

                // Sättigung (Saturation)
                Text("Sättigung", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                    value = saturation,
                    onValueChange = { newSat ->
                        saturation = newSat
                        val newHex = hsvToHex(hue, saturation, value)
                        hexInputText = newHex
                        onPaletteChange(palette.withHex(selectedField, newHex))
                    },
                    valueRange = 0f..1f,
                )

                // Helligkeit (Value)
                Text("Helligkeit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                    value = value,
                    onValueChange = { newVal ->
                        value = newVal
                        val newHex = hsvToHex(hue, saturation, value)
                        hexInputText = newHex
                        onPaletteChange(palette.withHex(selectedField, newHex))
                    },
                    valueRange = 0f..1f,
                )

                // Schnellauswahl-Farbfelder
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickColorSwatches.forEach { swatchHex ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(parseHexColorOrFallback(swatchHex, Color.Gray))
                                .border(
                                    width = if (swatchHex.equals(currentHex, ignoreCase = true)) 2.5.dp else 1.dp,
                                    color = if (swatchHex.equals(currentHex, ignoreCase = true)) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    },
                                    shape = CircleShape,
                                )
                                .clickable {
                                    val hsv = hexToHsv(swatchHex)
                                    hue = hsv[0]
                                    saturation = hsv[1]
                                    value = hsv[2]
                                    hexInputText = swatchHex
                                    onPaletteChange(palette.withHex(selectedField, swatchHex))
                                },
                        )
                    }
                }

                // Optionale direkte HEX-Eingabe
                OutlinedTextField(
                    value = hexInputText,
                    onValueChange = { raw ->
                        val cleaned = raw.trim().uppercase(Locale.US).take(7)
                        hexInputText = cleaned
                        onPaletteChange(palette.withHex(selectedField, cleaned))
                        if (ThemeValidator.isValidHexColor(cleaned)) {
                            val hsv = hexToHsv(cleaned)
                            hue = hsv[0]
                            saturation = hsv[1]
                            value = hsv[2]
                        }
                    },
                    label = { Text("HEX-Farbcode (#RRGGBB)") },
                    singleLine = true,
                    isError = !ThemeValidator.isValidHexColor(hexInputText),
                    supportingText = {
                        if (!ThemeValidator.isValidHexColor(hexInputText)) {
                            Text("Bitte gültiges 6-stelliges Format #RRGGBB eingeben.")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Live-Kontrastprüfung
        ValidationFeedbackCard(validation = validation)
    }
}

@Composable
private fun ValidationFeedbackCard(validation: ThemeSettingsManager.SaveValidationResult) {
    val ext = LocalExtendedFestivalColors.current
    val containerColor = when {
        validation.isValid -> MaterialTheme.colorScheme.secondaryContainer
        validation.errors.isNotEmpty() -> MaterialTheme.colorScheme.errorContainer
        else -> ext.warningContainer
    }
    val contentColor = when {
        validation.isValid -> MaterialTheme.colorScheme.onSecondaryContainer
        validation.errors.isNotEmpty() -> MaterialTheme.colorScheme.onErrorContainer
        else -> ext.onWarningContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (validation.isValid) {
                Text(
                    text = "✓ Kontrastprüfung bestanden (Hell- & Dunkelmodus ≥ 4,5:1)",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                )
            } else {
                Text(
                    text = "⚠️ Speichern gesperrt – ungültige Farbe oder zu geringer Kontrast (< 4,5:1):",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                )
                validation.errors.take(4).forEach { err ->
                    Text(text = "• $err", style = MaterialTheme.typography.labelSmall, color = contentColor)
                }
                validation.warnings.take(4).forEach { warn ->
                    Text(text = "• $warn", style = MaterialTheme.typography.labelSmall, color = contentColor)
                }
                val hiddenCount = (validation.errors.size + validation.warnings.size) -
                    (validation.errors.take(4).size + validation.warnings.take(4).size)
                if (hiddenCount > 0) {
                    Text(
                        text = "• … und $hiddenCount weitere Hinweise",
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor,
                    )
                }
            }
        }
    }
}

package com.rhz2026bandplaner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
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

internal enum class ColorRoleField(val label: String) {
    BACKGROUND("Hintergrund"),
    SURFACE("Kartenhintergrund"),
    PRIMARY_TEXT("Primäre Textfarbe"),
    SECONDARY_TEXT("Sekundäre Textfarbe"),
    ACCENT("Akzentfarbe"),
    WARNING("Warnfarbe"),
    ERROR("Fehlerfarbe"),
}

internal fun ColorSet.getHex(field: ColorRoleField): String = when (field) {
    ColorRoleField.BACKGROUND -> background
    ColorRoleField.SURFACE -> surface
    ColorRoleField.PRIMARY_TEXT -> primaryText
    ColorRoleField.SECONDARY_TEXT -> secondaryText
    ColorRoleField.ACCENT -> accent
    ColorRoleField.WARNING -> warning
    ColorRoleField.ERROR -> error
}

internal fun ColorSet.withHex(field: ColorRoleField, hex: String): ColorSet = when (field) {
    ColorRoleField.BACKGROUND -> copy(background = hex)
    ColorRoleField.SURFACE -> copy(surface = hex)
    ColorRoleField.PRIMARY_TEXT -> copy(primaryText = hex)
    ColorRoleField.SECONDARY_TEXT -> copy(secondaryText = hex)
    ColorRoleField.ACCENT -> copy(accent = hex)
    ColorRoleField.WARNING -> copy(warning = hex)
    ColorRoleField.ERROR -> copy(error = hex)
}

/**
 * Zentrale produktive Zustandsverwaltung für den Custom-Farbwähler im Theme-Editor.
 * Hält Hell-/Dunkelpalette, ausgewählte Farbrolle, HSV-Regler und HEX-Eingabe jederzeit synchron
 * und schließt veraltete Lambda-Captures (z. B. aus pointerInput) strukturell aus.
 */
internal class CustomColorEditorState(
    initialLightColors: ColorSet,
    initialDarkColors: ColorSet,
    initialDarkPalette: Boolean,
    initialSelectedField: ColorRoleField = ColorRoleField.ACCENT,
) {
    var draftCustomLight by mutableStateOf(initialLightColors)
        private set

    var draftCustomDark by mutableStateOf(initialDarkColors)
        private set

    var editingDarkPalette by mutableStateOf(initialDarkPalette)
        private set

    var selectedField by mutableStateOf(initialSelectedField)
        private set

    var hue by mutableFloatStateOf(0f)
        private set

    var saturation by mutableFloatStateOf(0f)
        private set

    var brightness by mutableFloatStateOf(0f)
        private set

    var hexInputText by mutableStateOf("")
        private set

    val activePalette: ColorSet
        get() = if (editingDarkPalette) draftCustomDark else draftCustomLight

    val currentHex: String
        get() = activePalette.getHex(selectedField)

    init {
        syncControlsFromCurrentSelection()
    }

    fun selectField(field: ColorRoleField) {
        selectedField = field
        syncControlsFromCurrentSelection()
    }

    fun selectPaletteMode(dark: Boolean) {
        editingDarkPalette = dark
        syncControlsFromCurrentSelection()
    }

    fun updateHue(newHue: Float) {
        hue = newHue.coerceIn(0f, 360f)
        applyCurrentHsvToSelectedField()
    }

    fun updateSaturation(newSaturation: Float) {
        saturation = newSaturation.coerceIn(0f, 1f)
        applyCurrentHsvToSelectedField()
    }

    fun updateBrightness(newBrightness: Float) {
        brightness = newBrightness.coerceIn(0f, 1f)
        applyCurrentHsvToSelectedField()
    }

    fun selectQuickSwatch(swatchHex: String) {
        val normalized = swatchHex.trim().uppercase(Locale.US)
        hexInputText = normalized
        writeSelectedFieldHex(normalized)
        if (ThemeValidator.isValidHexColor(normalized)) {
            val hsv = hexToHsv(normalized)
            hue = hsv[0]
            saturation = hsv[1]
            brightness = hsv[2]
        }
    }

    fun updateHexInput(rawInput: String) {
        val cleaned = rawInput.trim().uppercase(Locale.US).take(7)
        hexInputText = cleaned
        writeSelectedFieldHex(cleaned)
        if (ThemeValidator.isValidHexColor(cleaned)) {
            val hsv = hexToHsv(cleaned)
            hue = hsv[0]
            saturation = hsv[1]
            brightness = hsv[2]
        }
    }

    fun loadFromPreset(preset: ThemePreset) {
        draftCustomLight = preset.lightColors
        draftCustomDark = preset.darkColors
        syncControlsFromCurrentSelection()
    }

    private fun applyCurrentHsvToSelectedField() {
        val newHex = hsvToHex(hue, saturation, brightness)
        hexInputText = newHex
        writeSelectedFieldHex(newHex)
    }

    private fun writeSelectedFieldHex(newHex: String) {
        if (editingDarkPalette) {
            draftCustomDark = draftCustomDark.withHex(selectedField, newHex)
        } else {
            draftCustomLight = draftCustomLight.withHex(selectedField, newHex)
        }
    }

    private fun syncControlsFromCurrentSelection() {
        val hex = currentHex
        hexInputText = hex
        if (ThemeValidator.isValidHexColor(hex)) {
            val hsv = hexToHsv(hex)
            hue = hsv[0]
            saturation = hsv[1]
            brightness = hsv[2]
        }
    }
}

internal enum class ThemeSaveAction {
    BLOCKED_INVALID_INPUT,
    REQUIRE_CONTRAST_CONFIRMATION,
    SAVE_IMMEDIATELY,
}

/**
 * Produktive Entscheidungs- und Dialogsteuerung beim Speichern im Theme-Editor:
 * - Ungültige HEX-Farbcodes bleiben blockiert.
 * - Kontrastwarnungen öffnen den separaten Bestätigungsdialog („Weiter bearbeiten“ / „Trotzdem speichern“).
 * - Warnungsfreie Designs werden direkt gespeichert.
 */
internal class ThemeSaveConfirmationState {
    var showContrastWarningDialog by mutableStateOf(false)
        private set

    fun evaluateSaveAction(validation: ThemeSettingsManager.SaveValidationResult): ThemeSaveAction = when {
        !validation.canSave -> ThemeSaveAction.BLOCKED_INVALID_INPUT
        validation.requiresContrastConfirmation -> ThemeSaveAction.REQUIRE_CONTRAST_CONFIRMATION
        else -> ThemeSaveAction.SAVE_IMMEDIATELY
    }

    fun onSaveClicked(
        validation: ThemeSettingsManager.SaveValidationResult,
        onCommitSave: (allowContrastWarnings: Boolean) -> Unit,
    ): ThemeSaveAction {
        val action = evaluateSaveAction(validation)
        when (action) {
            ThemeSaveAction.BLOCKED_INVALID_INPUT -> showContrastWarningDialog = false
            ThemeSaveAction.REQUIRE_CONTRAST_CONFIRMATION -> showContrastWarningDialog = true
            ThemeSaveAction.SAVE_IMMEDIATELY -> {
                showContrastWarningDialog = false
                onCommitSave(false)
            }
        }
        return action
    }

    fun onContinueEditing() {
        showContrastWarningDialog = false
    }

    fun onConfirmSaveAnyway(
        validation: ThemeSettingsManager.SaveValidationResult,
        onCommitSave: (allowContrastWarnings: Boolean) -> Unit,
    ): Boolean {
        if (!validation.canSave) {
            showContrastWarningDialog = false
            return false
        }
        showContrastWarningDialog = false
        onCommitSave(true)
        return true
    }
}

/**
 * Pure Berechnungshelfer für interaktiven Regenbogen-Farbwähler und Scroll-Pfeil-Steuerung
 * (direkt in Unit-Tests verifizierbar).
 */
internal object ThemeEditorControlsMath {
    /**
     * Berechnet den Farbton (0f..360f) anhand einer horizontalen Tip-/Ziehposition auf der Regenbogenleiste.
     */
    fun calculateHueFromOffset(offsetX: Float, widthPx: Float): Float {
        if (widthPx <= 0f) return 0f
        val fraction = (offsetX / widthPx).coerceIn(0f, 1f)
        return fraction * 360f
    }

    /**
     * Normalisiert einen Farbton (0f..360f) auf den Anteil 0f..1f zur Marker-Positionierung.
     */
    fun calculateHueFraction(hue: Float): Float = (hue.coerceIn(0f, 360f) / 360f)

    /**
     * Ermittelt die Sichtbarkeit des linken und rechten Navigationspfeils einer horizontalen Scrollleiste.
     */
    fun computeScrollArrowVisibility(scrollValue: Int, maxValue: Int): Pair<Boolean, Boolean> {
        if (maxValue <= 0) return false to false
        val clamped = scrollValue.coerceIn(0, maxValue)
        return (clamped > 0) to (clamped < maxValue)
    }

    /**
     * Berechnet das nächste Scroll-Ziel nach Antippen eines Pfeils.
     */
    fun computeNextScrollOffset(currentValue: Int, maxValue: Int, delta: Int): Int {
        if (maxValue <= 0) return 0
        return (currentValue + delta).coerceIn(0, maxValue)
    }

    /**
     * Wandelt HSV-Werte in ein 6-stelliges HEX-Format (#RRGGBB) um.
     */
    fun hsvToHex(hue: Float, saturation: Float, value: Float): String {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
        val m = v - c
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return String.format(Locale.US, "#%02X%02X%02X", r, g, b)
    }

    /**
     * Wandelt ein 6-stelliges HEX-Format (#RRGGBB) plattformunabhängig in HSV [hue, sat, val] um.
     */
    fun hexToHsv(hex: String): FloatArray {
        val cleaned = hex.trim().removePrefix("#")
        if (cleaned.length != 6) return floatArrayOf(120f, 0.7f, 0.37f)
        val rgb = cleaned.toIntOrNull(16) ?: return floatArrayOf(120f, 0.7f, 0.37f)
        val r = ((rgb shr 16) and 0xFF) / 255f
        val g = ((rgb shr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        val hue = when {
            delta == 0f -> 0f
            max == r -> 60f * (((g - b) / delta) % 6f)
            max == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        val sat = if (max == 0f) 0f else delta / max
        return floatArrayOf(hue, sat, max)
    }
}

private fun hexToHsv(hex: String): FloatArray = ThemeEditorControlsMath.hexToHsv(hex)

private fun hsvToHex(hue: Float, saturation: Float, value: Float): String =
    ThemeEditorControlsMath.hsvToHex(hue, saturation, value)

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
    onSave: (UserThemeSettings, Boolean) -> Unit,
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
    val customEditorState = remember {
        CustomColorEditorState(
            initialLightColors = currentSettings.customLightColors ?: initialActiveTheme.lightColors,
            initialDarkColors = currentSettings.customDarkColors ?: initialActiveTheme.darkColors,
            initialDarkPalette = currentIsDarkMode,
            initialSelectedField = ColorRoleField.ACCENT,
        )
    }

    val draftCustomLight = customEditorState.draftCustomLight
    val draftCustomDark = customEditorState.draftCustomDark
    val editingDarkPalette = customEditorState.editingDarkPalette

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

    val saveConfirmationState = remember { ThemeSaveConfirmationState() }

    BackHandler(onBack = {
        if (saveConfirmationState.showContrastWarningDialog) {
            saveConfirmationState.onContinueEditing()
        } else {
            onDismiss()
        }
    })

    if (saveConfirmationState.showContrastWarningDialog) {
        ContrastWarningConfirmationDialog(
            warnings = saveValidation.warnings,
            darkTheme = currentIsDarkMode,
            onContinueEditing = { saveConfirmationState.onContinueEditing() },
            onSaveAnyway = {
                saveConfirmationState.onConfirmSaveAnyway(saveValidation) { allowWarnings ->
                    onSave(draftSettings, allowWarnings)
                }
            },
        )
    }

    // Sichere, kontrastgeprüfte Bedienoberfläche für den gesamten Theme-Editor, damit Bearbeitung
    // und Rückkehr zum automatischen Jahresdesign selbst bei extrem kontrastarmen eigenen Farben
    // jederzeit lesbar bleiben. Die Live-Vorschau (ThemeLivePreviewCard) zeigt weiterhin die
    // individuell gewählten Farben.
    RockharzPlanerTheme(
        themePreset = ThemePreset.DEFAULT_ROCKHARZ,
        darkTheme = currentIsDarkMode,
        applySystemBars = false,
    ) {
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
                                onClick = {
                                    saveConfirmationState.onSaveClicked(saveValidation) { allowWarnings ->
                                        onSave(draftSettings, allowWarnings)
                                    }
                                },
                                enabled = saveValidation.canSave,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Speichern")
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            val density = LocalDensity.current
            val isImeVisible = WindowInsets.ime.getBottom(density) > 0
            val isCompactScreen = LocalConfiguration.current.screenHeightDp < 700
            val useCompactPreview = isImeVisible || isCompactScreen

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                // 1. Fixierte Live-Vorschau außerhalb des scrollbaren Bearbeitungsbereichs
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = 16.dp,
                                vertical = if (useCompactPreview) 6.dp else 10.dp,
                            ),
                        verticalArrangement = Arrangement.spacedBy(if (useCompactPreview) 4.dp else 6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Live-Vorschau",
                                style = if (useCompactPreview) {
                                    MaterialTheme.typography.titleSmall
                                } else {
                                    MaterialTheme.typography.titleMedium
                                },
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = !editingDarkPalette,
                                    onClick = { customEditorState.selectPaletteMode(false) },
                                    label = { Text("☀️ Hell", fontSize = 12.sp) },
                                    modifier = Modifier.height(if (useCompactPreview) 30.dp else 34.dp),
                                )
                                FilterChip(
                                    selected = editingDarkPalette,
                                    onClick = { customEditorState.selectPaletteMode(true) },
                                    label = { Text("🌙 Dunkel", fontSize = 12.sp) },
                                    modifier = Modifier.height(if (useCompactPreview) 30.dp else 34.dp),
                                )
                            }
                        }

                        ThemeLivePreviewCard(
                            previewPreset = previewThemePreset,
                            darkTheme = editingDarkPalette,
                            compact = useCompactPreview,
                        )
                    }
                }

                HorizontalDivider()

                // Scrollbarer Bearbeitungsbereich unterhalb der fixierten Live-Vorschau
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // 2. Modus-Auswahl (mehrzeilig, alle drei Modi unmittelbar sichtbar)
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
                            CustomColorEditorSection(
                                state = customEditorState,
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
    compact: Boolean = false,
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
                    .padding(if (compact) 6.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
            ) {
                // Tagesüberschrift
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 8.dp, vertical = if (compact) 3.dp else 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Donnerstag, 02. Juli",
                        fontWeight = FontWeight.Bold,
                        fontSize = if (compact) 11.sp else 12.sp,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Text(
                        text = "🎸 2  ▼",
                        fontWeight = FontWeight.Bold,
                        fontSize = if (compact) 11.sp else 12.sp,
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
                            .padding(horizontal = 10.dp, vertical = if (compact) 5.dp else 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Arch Enemy",
                                fontWeight = FontWeight.Bold,
                                fontSize = if (compact) 13.sp else 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Dark Stage • Melodic Death Metal",
                                fontSize = if (compact) 10.sp else 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = "21:00 - 22:00",
                            fontSize = if (compact) 10.sp else 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(end = 6.dp),
                        )
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Favorit",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(if (compact) 16.dp else 18.dp),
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
                        .padding(horizontal = 8.dp, vertical = if (compact) 3.dp else 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "⚠️ Warnmeldung: Überschneidung mit Autogrammstunde",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = ext.onWarningContainer,
                    )
                }
            }
        }
    }
}

/**
 * Horizontal scrollbare Auswahlleiste mit automatisch ein-/ausgeblendeten, antippbaren
 * Navigationspfeilen links und rechts, sobald in der jeweiligen Richtung weitere Inhalte existieren.
 */
@Composable
private fun HorizontalScrollableStripWithArrows(
    modifier: Modifier = Modifier,
    horizontalSpacingDp: Int = 6,
    scrollStepPx: Int = 260,
    content: @Composable RowScope.() -> Unit,
) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val arrowVisibility by remember {
        derivedStateOf {
            ThemeEditorControlsMath.computeScrollArrowVisibility(
                scrollValue = scrollState.value,
                maxValue = scrollState.maxValue,
            )
        }
    }
    val showLeftArrow = arrowVisibility.first
    val showRightArrow = arrowVisibility.second

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showLeftArrow) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .clickable {
                        val target = ThemeEditorControlsMath.computeNextScrollOffset(
                            currentValue = scrollState.value,
                            maxValue = scrollState.maxValue,
                            delta = -scrollStepPx,
                        )
                        scope.launch { scrollState.animateScrollTo(target) }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Nach links scrollen",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(scrollState),
            horizontalArrangement = Arrangement.spacedBy(horizontalSpacingDp.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )

        if (showRightArrow) {
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .clickable {
                        val target = ThemeEditorControlsMath.computeNextScrollOffset(
                            currentValue = scrollState.value,
                            maxValue = scrollState.maxValue,
                            delta = scrollStepPx,
                        )
                        scope.launch { scrollState.animateScrollTo(target) }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Nach rechts scrollen",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Interaktiver Regenbogen-Farbtonwähler ohne separaten Slider:
 * Unterstützt direktes Antippen und stufenloses Ziehen mit kontrastreichem Auswahlmarker.
 */
@Composable
private fun InteractiveRainbowHueBar(
    hue: Float,
    onHueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var trackWidthPx by remember { mutableIntStateOf(0) }
    val currentOnHueChange by rememberUpdatedState(onHueChange)
    val density = LocalDensity.current
    val markerSizeDp = 28.dp
    val markerSizePx = with(density) { markerSizeDp.roundToPx() }
    val clampedHue = hue.coerceIn(0f, 360f)
    val hueColor = remember(clampedHue) {
        parseHexColorOrFallback(ThemeEditorControlsMath.hsvToHex(clampedHue, 1f, 1f), Color.Red)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .testTag("interactive_rainbow_hue_bar")
            .onSizeChanged { trackWidthPx = it.width }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat()
                    currentOnHueChange(ThemeEditorControlsMath.calculateHueFromOffset(down.position.x, width))
                    drag(down.id) { change ->
                        change.consume()
                        currentOnHueChange(ThemeEditorControlsMath.calculateHueFromOffset(change.position.x, width))
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        // Regenbogen-Leiste als direkter Farbton-Slider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(11.dp))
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
                )
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(11.dp)),
        )

        // Kontrastreicher Auswahlmarker direkt auf dem Regenbogen (doppelter Dunkel-/Weiß-Ring)
        if (trackWidthPx > 0) {
            val usableWidth = (trackWidthPx - markerSizePx).coerceAtLeast(0)
            val markerOffsetX = (ThemeEditorControlsMath.calculateHueFraction(clampedHue) * usableWidth).roundToInt()
            Box(
                modifier = Modifier
                    .offset { IntOffset(markerOffsetX, 0) }
                    .size(markerSizeDp)
                    .clip(CircleShape)
                    .background(Color(0xFF111111))
                    .padding(2.5.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding(2.5.dp)
                    .clip(CircleShape)
                    .background(hueColor),
            )
        }
    }
}

@Composable
private fun CustomColorEditorSection(
    state: CustomColorEditorState,
    availableThemes: List<ThemePreset>,
    validation: ThemeSettingsManager.SaveValidationResult,
) {
    val palette = state.activePalette
    val isDarkPalette = state.editingDarkPalette
    val selectedField = state.selectedField
    val currentHex = state.currentHex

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

        // Basis-Vorlage zum Starten übernehmen (mit automatischen Scroll-Pfeilen)
        HorizontalScrollableStripWithArrows(horizontalSpacingDp = 6) {
            Text(
                text = "Vorlage:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            availableThemes.forEach { preset ->
                TextButton(onClick = { state.loadFromPreset(preset) }) {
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
                            .testTag("color_role_row_${field.name}")
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                            )
                            .clickable { state.selectField(field) }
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
                            modifier = Modifier.testTag("color_role_hex_${field.name}"),
                        )
                    }
                }
            }
        }

        // Visueller Farbwähler (interaktiver Regenbogen + Sättigung/Helligkeit + Swatches + HEX)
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
                            .testTag("selected_color_preview_swatch")
                            .semantics { stateDescription = currentHex.uppercase(Locale.US) }
                            .clip(RoundedCornerShape(6.dp))
                            .background(parseHexColorOrFallback(currentHex, Color.Gray))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)),
                    )
                }

                // Direkter interaktiver Regenbogen-Farbtonwähler (Tippen & Ziehen, kein separater Slider)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Farbton (Tippen oder Ziehen)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${state.hue.roundToInt()}°",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("hue_degree_label"),
                    )
                }
                InteractiveRainbowHueBar(
                    hue = state.hue,
                    onHueChange = { newHue -> state.updateHue(newHue) },
                )

                // Sättigung (Saturation)
                Text("Sättigung", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                    value = state.saturation,
                    onValueChange = { newSat -> state.updateSaturation(newSat) },
                    valueRange = 0f..1f,
                    modifier = Modifier.testTag("saturation_slider"),
                )

                // Helligkeit (Value)
                Text("Helligkeit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                    value = state.brightness,
                    onValueChange = { newVal -> state.updateBrightness(newVal) },
                    valueRange = 0f..1f,
                    modifier = Modifier.testTag("brightness_slider"),
                )

                // Schnellauswahl-Farbfelder (mit automatischen Scroll-Pfeilen links/rechts)
                HorizontalScrollableStripWithArrows(horizontalSpacingDp = 8) {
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
                                .clickable { state.selectQuickSwatch(swatchHex) },
                        )
                    }
                }

                // Optionale direkte HEX-Eingabe
                OutlinedTextField(
                    value = state.hexInputText,
                    onValueChange = { raw -> state.updateHexInput(raw) },
                    label = { Text("HEX-Farbcode (#RRGGBB)") },
                    singleLine = true,
                    isError = !ThemeValidator.isValidHexColor(state.hexInputText),
                    supportingText = {
                        if (!ThemeValidator.isValidHexColor(state.hexInputText)) {
                            Text("Bitte gültiges 6-stelliges Format #RRGGBB eingeben.")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hex_color_input"),
                )
            }
        }

        // Live-Kontrastprüfung
        ValidationFeedbackCard(validation = validation)
    }
}

@Composable
private fun ContrastWarningConfirmationDialog(
    warnings: List<String>,
    darkTheme: Boolean,
    onContinueEditing: () -> Unit,
    onSaveAnyway: () -> Unit,
) {
    // Isoliertes, kontrastgeprüftes Standard-Theme, damit die Sicherheitsabfrage
    // unabhängig von selbst gewählten Farben stets einwandfrei lesbar bleibt.
    RockharzPlanerTheme(
        themePreset = ThemePreset.DEFAULT_ROCKHARZ,
        darkTheme = darkTheme,
        applySystemBars = false,
    ) {
        val ext = LocalExtendedFestivalColors.current
        val scheme = MaterialTheme.colorScheme
        AlertDialog(
            onDismissRequest = onContinueEditing,
            containerColor = scheme.surface,
            titleContentColor = scheme.onSurface,
            textContentColor = scheme.onSurface,
            title = {
                Text(
                    text = "Geringer Farbkontrast",
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Einige deiner ausgewählten Farben weisen einen zu geringen Kontrast auf. Dadurch können Texte und Bedienelemente möglicherweise schwer lesbar sein. Möchtest du dein Design trotzdem speichern?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                    )
                    if (warnings.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(ext.warningContainer)
                                .border(1.dp, ext.warning.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            warnings.take(3).forEach { warn ->
                                Text(
                                    text = "• $warn",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.onWarningContainer,
                                )
                            }
                            val hidden = warnings.size - warnings.take(3).size
                            if (hidden > 0) {
                                Text(
                                    text = "• … und $hidden weitere Kontrasthinweise",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ext.onWarningContainer,
                                )
                            }
                        }
                    }
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = onContinueEditing,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.primary),
                    border = BorderStroke(1.dp, scheme.primary),
                ) {
                    Text("Weiter bearbeiten")
                }
            },
            confirmButton = {
                Button(
                    onClick = onSaveAnyway,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                    ),
                ) {
                    Text("Trotzdem speichern")
                }
            },
        )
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
                val heading = if (validation.errors.isNotEmpty()) {
                    "⚠️ Speichern gesperrt – ungültige Farbwerte (#RRGGBB):"
                } else {
                    "⚠️ Kontrasthinweis (< 4,5:1) – Speichern erfordert Bestätigung:"
                }
                Text(
                    text = heading,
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

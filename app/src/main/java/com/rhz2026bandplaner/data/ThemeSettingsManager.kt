package com.rhz2026bandplaner.data

import android.content.SharedPreferences

/**
 * Zentrale Definition der ROCKHARZ-Jahresdesigns (2025, 2026, 2027) und alternativen Presets.
 *
 * Quellen der Jahresdesigns:
 * - 2025: Historischer Snapshot von rockharz-festival.com (Wayback Machine 2025-06-17,
 *   tiefes Karminrot #1F0100/#3F0401/#4A0000 mit warmem Pergament #F7D3B4 und Glut-Gold #FAAF73).
 * - 2026: Historischer Snapshot von rockharz-festival.com (Wayback Machine 2026-06-04,
 *   tiefes Moos-/Tannengrün #001500/#113500/#183E09 mit warmem Elfenbein #FFF6D3 und Salbei-Gold #E3E8B7/#E4AD7B).
 * - 2027: Aktuelles Design von rockharz-festival.com (Header 2027,
 *   tiefes Mitternachts-Petrol #00151C/#1E2830 mit Pergament #E5E2D7 und Bernstein-Gold #FFC672/#EAAD67).
 *
 * Alle Hell- und Dunkelpaletten sind individuell gestaltet und erfüllen WCAG AA (>= 4.5:1) ohne Warnungen.
 */
object FestivalThemeCatalog {

    val ROCKHARZ_2025 = ThemePreset(
        themeId = "theme_rockharz_2025",
        name = "ROCKHARZ 2025",
        festivalYearRef = 2025,
        lightColors = ColorSet(
            background = "#FBF3EE",
            surface = "#FFFDFB",
            primaryText = "#260807",
            secondaryText = "#613430",
            accent = "#8E0000",
            warning = "#993E00",
            error = "#A30026",
        ),
        darkColors = ColorSet(
            background = "#1A0403",
            surface = "#2D0B09",
            primaryText = "#F7DFC9",
            secondaryText = "#D4AE92",
            accent = "#FAAF73",
            warning = "#FFD166",
            error = "#FF7A8A",
        ),
    )

    val ROCKHARZ_2026 = ThemePreset(
        themeId = "theme_rockharz_2026",
        name = "ROCKHARZ 2026",
        festivalYearRef = 2026,
        lightColors = ColorSet(
            background = "#F5F2E4",
            surface = "#FDFBF2",
            primaryText = "#15240B",
            secondaryText = "#435634",
            accent = "#25530E",
            warning = "#8F4B00",
            error = "#A91D1D",
        ),
        darkColors = ColorSet(
            background = "#0A1606",
            surface = "#16290F",
            primaryText = "#F5EED2",
            secondaryText = "#C4CCA3",
            accent = "#B2D96C",
            warning = "#F5C26B",
            error = "#FF7B7B",
        ),
    )

    val ROCKHARZ_2027 = ThemePreset(
        themeId = "theme_rockharz_2027",
        name = "ROCKHARZ 2027",
        festivalYearRef = 2027,
        lightColors = ColorSet(
            background = "#ECF3F5",
            surface = "#F8FCFD",
            primaryText = "#0B2229",
            secondaryText = "#36555E",
            accent = "#005F73",
            warning = "#9A4D00",
            error = "#B31B34",
        ),
        darkColors = ColorSet(
            background = "#07161C",
            surface = "#13262F",
            primaryText = "#EAE5D9",
            secondaryText = "#A6BFC6",
            accent = "#FFC672",
            warning = "#FFE082",
            error = "#FF7A7A",
        ),
    )

    val ROCKHARZ_STANDARD = ThemePreset(
        themeId = ThemePreset.DEFAULT_ROCKHARZ.themeId,
        name = "ROCKHARZ Standard – Grün",
        festivalYearRef = null,
        lightColors = ThemePreset.DEFAULT_ROCKHARZ.lightColors,
        darkColors = ThemePreset.DEFAULT_ROCKHARZ.darkColors,
    )

    val INFERNO = ThemePreset(
        themeId = "theme_inferno",
        name = "Inferno – Rot/Orange",
        festivalYearRef = null,
        lightColors = ColorSet(
            background = "#FFF4EC",
            surface = "#FFFBF8",
            primaryText = "#2B1008",
            secondaryText = "#6B3B2A",
            accent = "#BF360C",
            warning = "#9E4700",
            error = "#B71C1C",
        ),
        darkColors = ColorSet(
            background = "#1A0C08",
            surface = "#2A150F",
            primaryText = "#FDECE4",
            secondaryText = "#D6A896",
            accent = "#FF8A50",
            warning = "#FFD54F",
            error = "#FF6E6E",
        ),
    )

    val STEEL = ThemePreset(
        themeId = "theme_steel",
        name = "Steel – Blau/Stahlgrau",
        festivalYearRef = null,
        lightColors = ColorSet(
            background = "#EDF1F6",
            surface = "#F9FBFD",
            primaryText = "#101B28",
            secondaryText = "#44566A",
            accent = "#145388",
            warning = "#9C4A00",
            error = "#B71C1C",
        ),
        darkColors = ColorSet(
            background = "#0E141B",
            surface = "#1A232E",
            primaryText = "#E6EEF7",
            secondaryText = "#9EB1C6",
            accent = "#64B5F6",
            warning = "#FFCA61",
            error = "#FF7373",
        ),
    )

    val PURPLE_METAL = ThemePreset(
        themeId = "theme_purple_metal",
        name = "Purple Metal – Violett",
        festivalYearRef = null,
        lightColors = ColorSet(
            background = "#F4EFFA",
            surface = "#FCF9FF",
            primaryText = "#1E102C",
            secondaryText = "#55406B",
            accent = "#6A1B9A",
            warning = "#9A4A00",
            error = "#B71C1C",
        ),
        darkColors = ColorSet(
            background = "#140E1D",
            surface = "#221831",
            primaryText = "#EFE6FA",
            secondaryText = "#B7A4CF",
            accent = "#CE93D8",
            warning = "#FFD166",
            error = "#FF758F",
        ),
    )

    fun mainPackagePresets(): List<ThemePreset> = listOf(
        ROCKHARZ_2027,
        ROCKHARZ_2026,
        ROCKHARZ_STANDARD,
        INFERNO,
        STEEL,
        PURPLE_METAL,
    )

    fun archivePackagePresets(): List<ThemePreset> = listOf(
        ROCKHARZ_2027,
        ROCKHARZ_2026,
        ROCKHARZ_2025,
        ROCKHARZ_STANDARD,
        INFERNO,
        STEEL,
        PURPLE_METAL,
    )
}

/**
 * Verwaltet persistente Theme-Einstellungen über die bestehende Domänenarchitektur
 * ([UserThemeSettings], [UserThemeSettingsSerializer], [ThemeValidator]).
 */
object ThemeSettingsManager {

    const val KEY_THEME_SETTINGS_JSON = "user_theme_settings_json"
    const val KEY_LEGACY_DARK_MODE = "is_dark_mode"

    private val persistenceLock = Any()

    data class LoadedThemeSettings(
        val settings: UserThemeSettings,
        val hadCorruptedSettings: Boolean = false,
    )

    data class SaveValidationResult(
        val isValid: Boolean,
        val errors: List<String> = emptyList(),
        val warnings: List<String> = emptyList(),
    ) {
        /** Speichern ist möglich, sobald keine formalen Fehler (z. B. ungültige HEX-Farbcodes) vorliegen. */
        val canSave: Boolean
            get() = errors.isEmpty()

        /** Kontrastwarnungen ohne formale Fehler erfordern eine ausdrückliche Bestätigung beim Speichern. */
        val requiresContrastConfirmation: Boolean
            get() = errors.isEmpty() && warnings.isNotEmpty()
    }

    fun loadSettings(prefs: SharedPreferences): LoadedThemeSettings {
        val legacyIsDark = prefs.getBoolean(KEY_LEGACY_DARK_MODE, true)
        val fallbackDarkMode = if (legacyIsDark) DarkThemeMode.DARK else DarkThemeMode.LIGHT
        val rawJson = prefs.getString(KEY_THEME_SETTINGS_JSON, null)

        if (rawJson.isNullOrBlank()) {
            return LoadedThemeSettings(
                settings = UserThemeSettings(
                    selectionMode = ThemeSelectionMode.AUTOMATIC,
                    darkThemeMode = fallbackDarkMode,
                ),
                hadCorruptedSettings = false,
            )
        }

        return try {
            val parsed = UserThemeSettingsSerializer.fromJson(rawJson)
            if (isCorruptedSettings(parsed)) {
                LoadedThemeSettings(
                    settings = UserThemeSettings(
                        selectionMode = ThemeSelectionMode.AUTOMATIC,
                        darkThemeMode = fallbackDarkMode,
                    ),
                    hadCorruptedSettings = true,
                )
            } else {
                LoadedThemeSettings(settings = parsed, hadCorruptedSettings = false)
            }
        } catch (_: Exception) {
            LoadedThemeSettings(
                settings = UserThemeSettings(
                    selectionMode = ThemeSelectionMode.AUTOMATIC,
                    darkThemeMode = fallbackDarkMode,
                ),
                hadCorruptedSettings = true,
            )
        }
    }

    private fun isCorruptedSettings(settings: UserThemeSettings): Boolean {
        return when (settings.selectionMode) {
            ThemeSelectionMode.AUTOMATIC -> false
            ThemeSelectionMode.MANUAL_PRESET -> {
                if (settings.manualPresetId.isNullOrBlank()) return true
                val snapshot = settings.manualPresetSnapshot
                snapshot != null && ThemeValidator.validateTheme(snapshot) is ThemeValidationResult.Error
            }
            ThemeSelectionMode.CUSTOM_COLORS -> {
                val light = settings.customLightColors ?: return true
                val dark = settings.customDarkColors ?: return true
                val (lErr, _) = ThemeValidator.validateColorSet(light, "Custom Light")
                val (dErr, _) = ThemeValidator.validateColorSet(dark, "Custom Dark")
                // Nur formale Fehler (z. B. ungültige HEX-Codes) gelten als beschädigt;
                // ausdrücklich bestätigte Designs mit geringem Kontrast müssen erhalten bleiben.
                lErr.isNotEmpty() || dErr.isNotEmpty()
            }
        }
    }

    fun validateForSave(
        settings: UserThemeSettings,
        availableThemes: List<ThemePreset> = emptyList(),
    ): SaveValidationResult {
        return when (settings.selectionMode) {
            ThemeSelectionMode.AUTOMATIC -> SaveValidationResult(isValid = true)
            ThemeSelectionMode.MANUAL_PRESET -> {
                val id = settings.manualPresetId
                if (id.isNullOrBlank()) {
                    return SaveValidationResult(
                        isValid = false,
                        errors = listOf("Bitte ein Design-Preset auswählen."),
                    )
                }
                val candidate = settings.manualPresetSnapshot?.takeIf { it.themeId == id }
                    ?: availableThemes.firstOrNull { it.themeId == id }
                if (candidate == null) {
                    return SaveValidationResult(
                        isValid = false,
                        errors = listOf("Ausgewähltes Design-Preset '$id' ist nicht verfügbar."),
                    )
                }
                when (val res = ThemeValidator.validateTheme(candidate)) {
                    is ThemeValidationResult.Error -> SaveValidationResult(
                        isValid = false,
                        errors = res.errors,
                        warnings = res.warnings,
                    )
                    is ThemeValidationResult.Success -> SaveValidationResult(
                        isValid = res.warnings.isEmpty(),
                        errors = emptyList(),
                        warnings = res.warnings,
                    )
                }
            }
            ThemeSelectionMode.CUSTOM_COLORS -> {
                val errors = mutableListOf<String>()
                val warnings = mutableListOf<String>()

                val light = settings.customLightColors
                if (light == null) {
                    errors.add("Hellmodus-Farbpalette fehlt.")
                } else {
                    val (lErr, lWarn) = ThemeValidator.validateColorSet(light, "Hellmodus")
                    errors.addAll(lErr)
                    warnings.addAll(lWarn)
                }

                val dark = settings.customDarkColors
                if (dark == null) {
                    errors.add("Dunkelmodus-Farbpalette fehlt.")
                } else {
                    val (dErr, dWarn) = ThemeValidator.validateColorSet(dark, "Dunkelmodus")
                    errors.addAll(dErr)
                    warnings.addAll(dWarn)
                }

                SaveValidationResult(
                    isValid = errors.isEmpty() && warnings.isEmpty(),
                    errors = errors,
                    warnings = warnings,
                )
            }
        }
    }

    fun saveSettings(
        prefs: SharedPreferences,
        settings: UserThemeSettings,
        availableThemes: List<ThemePreset> = emptyList(),
        allowContrastWarnings: Boolean = false,
    ): Boolean = synchronized(persistenceLock) {
        if (FestivalRepositoryManager.isLocked()) {
            return false
        }
        val validation = validateForSave(settings, availableThemes)
        if (!validation.canSave) {
            return false
        }
        if (validation.requiresContrastConfirmation && !allowContrastWarnings) {
            return false
        }
        return try {
            val serialized = UserThemeSettingsSerializer.toJson(settings)
            val editor = prefs.edit()
            editor.putString(KEY_THEME_SETTINGS_JSON, serialized)
            when (settings.darkThemeMode) {
                DarkThemeMode.DARK -> editor.putBoolean(KEY_LEGACY_DARK_MODE, true)
                DarkThemeMode.LIGHT -> editor.putBoolean(KEY_LEGACY_DARK_MODE, false)
                DarkThemeMode.SYSTEM -> Unit
            }
            val commitSuccess = editor.commit()
            if (!commitSuccess) {
                FestivalRepositoryManager.lockStorage()
            }
            commitSuccess
        } catch (e: Exception) {
            e.printStackTrace()
            FestivalRepositoryManager.lockStorage()
            false
        }
    }

    fun isEffectiveDarkMode(settings: UserThemeSettings, systemIsDark: Boolean): Boolean {
        return when (settings.darkThemeMode) {
            DarkThemeMode.DARK -> true
            DarkThemeMode.LIGHT -> false
            DarkThemeMode.SYSTEM -> systemIsDark
        }
    }

    fun toggleDarkMode(settings: UserThemeSettings, currentlyDark: Boolean): UserThemeSettings {
        val nextMode = if (currentlyDark) DarkThemeMode.LIGHT else DarkThemeMode.DARK
        return settings.copy(darkThemeMode = nextMode)
    }

    fun resolveThemeForDisplay(
        settings: UserThemeSettings,
        viewedYear: Int,
        availableThemes: List<ThemePreset>,
        yearThemePresetId: String? = null,
        hadCorruptedSettings: Boolean = false,
    ): ThemePreset {
        if (hadCorruptedSettings) {
            return ThemePreset.DEFAULT_ROCKHARZ
        }
        if (settings.selectionMode == ThemeSelectionMode.CUSTOM_COLORS) {
            val validation = validateForSave(settings, availableThemes)
            if (!validation.canSave) {
                return ThemePreset.DEFAULT_ROCKHARZ
            }
        }
        return ThemeValidator.resolveActiveTheme(
            settings = settings,
            viewedYear = viewedYear,
            availableThemes = availableThemes,
            defaultTheme = ThemePreset.DEFAULT_ROCKHARZ,
            yearThemePresetId = yearThemePresetId,
        )
    }
}

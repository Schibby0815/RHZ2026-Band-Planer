package com.rhz2026bandplaner.data

import com.rhz2026bandplaner.logic.FESTIVAL_ZONE
import java.time.Clock
import java.time.LocalDateTime

enum class ImageType {
    LOGO,
    PHOTO,
    BANNER
}

data class LicenseInfo(
    val licenseName: String,
    val spdxId: String? = null,
    val url: String? = null,
    val attributionText: String? = null,
    val modificationNotice: String? = null,
)

/**
 * Inhaltsgebundener Freigabe- und Widerrufsnachweis für Bandmedien (Phase 09D).
 *
 * Sicherheitsprinzip:
 * - Ein rohes `isApproved`-Feld in JSON bleibt verboten.
 * - Die Freigabe (`isApproved = true`) entsteht ausschließlich nach erfolgreicher Verifikation
 *   von Paketintegrität/-signatur, Band-/Bild-/SHA-256-Bindung, vollständigem Lizenzblock und
 *   deterministischem `approvalSha256` im [FestivalDataPackageValidator].
 * - Bei `status == STATUS_REVOKED` wird das Bild sofort gesperrt und aus allen Caches/Offline-Speichern entfernt.
 */
data class MediaVerification(
    val status: String,
    val verifiedBandId: String,
    val verifiedImageId: String,
    val verifiedSha256: String,
    val verifiedAt: String,
    val approvalSha256: String,
    val sourceUrl: String? = null,
    val revokedAt: String? = null,
    val revocationReason: String? = null,
) {
    val isRevoked: Boolean
        get() = status == STATUS_REVOKED

    fun isValidVerifiedFor(bandId: String, image: BandImage): Boolean {
        val cleanBandId = bandId.trim()
        val cleanImageId = image.imageId.trim()
        val cleanChecksum = image.checksum?.trim()?.lowercase() ?: return false
        if (cleanBandId.isEmpty() || cleanImageId.isEmpty()) return false
        if (status != STATUS_VERIFIED) return false
        if (verifiedBandId != cleanBandId) return false
        if (verifiedImageId != cleanImageId) return false
        if (!SHA256_HEX_REGEX.matches(cleanChecksum)) return false
        if (!verifiedSha256.equals(cleanChecksum, ignoreCase = true)) return false
        if (!SHA256_HEX_REGEX.matches(approvalSha256)) return false
        if (!ISO_UTC_TIMESTAMP_REGEX.matches(verifiedAt)) return false
        val cleanSourceUrl = sourceUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanSourceUrl != null && !MediaValidator.isSecureUrl(cleanSourceUrl)) return false
        val expectedApprovalHash = computeApprovalSha256(cleanBandId, image)
        return approvalSha256.equals(expectedApprovalHash, ignoreCase = true)
    }

    fun isValidRevocationFor(bandId: String, image: BandImage): Boolean {
        val cleanBandId = bandId.trim()
        val cleanImageId = image.imageId.trim()
        if (cleanBandId.isEmpty() || cleanImageId.isEmpty()) return false
        if (status != STATUS_REVOKED) return false
        if (verifiedBandId != cleanBandId || verifiedImageId != cleanImageId) return false
        if (!SHA256_HEX_REGEX.matches(verifiedSha256)) return false
        if (!SHA256_HEX_REGEX.matches(approvalSha256)) return false
        if (!ISO_UTC_TIMESTAMP_REGEX.matches(verifiedAt)) return false
        val cleanRevokedAt = revokedAt?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanRevokedAt != null && !ISO_UTC_TIMESTAMP_REGEX.matches(cleanRevokedAt)) return false
        return true
    }

    companion object {
        const val STATUS_VERIFIED: String = "VERIFIED"
        const val STATUS_REVOKED: String = "REVOKED"
        const val APPROVAL_DOMAIN: String = "RHZ-MEDIA-APPROVAL-V1"
        val SHA256_HEX_REGEX: Regex = Regex("^[a-fA-F0-9]{64}$")
        val ISO_UTC_TIMESTAMP_REGEX: Regex =
            Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(?:\\.\\d+)?(?:Z|[+-]\\d{2}:\\d{2})$")

        fun computeApprovalSha256(bandId: String, image: BandImage): String {
            val lic = image.license
            val fields = listOf(
                APPROVAL_DOMAIN,
                bandId.trim(),
                image.imageId.trim(),
                image.imageType.name,
                image.url.trim(),
                image.localAssetPath?.trim().orEmpty(),
                image.checksum?.trim()?.lowercase().orEmpty(),
                image.author?.trim().orEmpty(),
                image.sourceUrl?.trim().orEmpty(),
                lic?.licenseName?.trim().orEmpty(),
                lic?.spdxId?.trim().orEmpty(),
                lic?.url?.trim().orEmpty(),
                lic?.attributionText?.trim().orEmpty(),
                lic?.modificationNotice?.trim().orEmpty(),
            )
            val canonical = fields.joinToString("\n") { "${it.length}:$it" }
            return FestivalDataPackageValidator.computeSha256(canonical.toByteArray(Charsets.UTF_8))
        }
    }
}

data class BandImage(
    val imageId: String,
    val imageType: ImageType = ImageType.PHOTO,
    val url: String,
    val caption: String? = null,
    val author: String? = null,
    val sourceUrl: String? = null,
    val license: LicenseInfo? = null,
    val checksum: String? = null,
    val isApproved: Boolean = false,
    val title: String? = null,
    val localAssetPath: String? = null,
    val mimeType: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val fileSizeBytes: Long? = null,
    val focalBiasY: Float? = null,
    val mediaVerification: MediaVerification? = null,
)

data class DataSourceRef(
    val sourceId: String,
    val sourceName: String,
    val url: String? = null,
    val fetchedAt: String? = null,
    val license: LicenseInfo? = null,
)

data class SpotifyVerification(
    val status: String,
    val verifiedBandId: String,
    val verifiedSpotifyId: String,
    val verifiedAt: String,
    val approvalSha256: String,
    val sourceUrl: String? = null,
) {
    fun isValidFor(
        bandId: String,
        spotifyId: String?,
        spotifyUrl: String? = null,
    ): Boolean {
        val cleanBandId = bandId.trim()
        val cleanSpId = spotifyId?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        if (cleanBandId.isEmpty()) return false
        if (status != STATUS_VERIFIED) return false
        if (verifiedBandId != cleanBandId) return false
        if (verifiedSpotifyId != cleanSpId) return false
        if (!SPOTIFY_ARTIST_ID_REGEX.matches(cleanSpId)) return false
        if (!SHA256_HEX_REGEX.matches(approvalSha256)) return false
        if (!ISO_UTC_TIMESTAMP_REGEX.matches(verifiedAt)) return false
        val expectedUrl = "https://open.spotify.com/artist/$cleanSpId"
        val cleanSpUrl = spotifyUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanSpUrl != null && cleanSpUrl != expectedUrl) return false
        val cleanSourceUrl = sourceUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanSourceUrl != null && !MediaValidator.isSecureUrl(cleanSourceUrl)) return false
        return true
    }

    companion object {
        const val STATUS_VERIFIED: String = "VERIFIED"
        val SPOTIFY_ARTIST_ID_REGEX: Regex = Regex("^[A-Za-z0-9]{22}$")
        val SHA256_HEX_REGEX: Regex = Regex("^[a-fA-F0-9]{64}$")
        val ISO_UTC_TIMESTAMP_REGEX: Regex =
            Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(?:\\.\\d+)?(?:Z|[+-]\\d{2}:\\d{2})$")
    }
}

data class Band(
    val bandId: String,
    val name: String,
    val alternativeNames: List<String> = emptyList(),
    val country: String? = null,
    val countryCode: String? = null,
    val foundedYear: Int? = null,
    val genre: String? = null,
    val subgenres: List<String> = emptyList(),
    val description: String? = null,
    val trivia: String? = null,
    val spotifyUrl: String? = null,
    val spotifyId: String? = null,
    val spotifyVerification: SpotifyVerification? = null,
    val musicBrainzId: String? = null,
    val wikidataId: String? = null,
    val logoUrl: String? = null,
    val images: List<BandImage> = emptyList(),
    val revokedImages: List<BandImage> = emptyList(),
    val sources: List<DataSourceRef> = emptyList(),
)

enum class EventStatus {
    ANNOUNCED,
    SCHEDULED,
    SHIFTED,
    CANCELLED
}

data class FestivalEvent(
    val eventId: String,
    val bandId: String,
    val festivalId: String,
    val type: EventType = EventType.BAND,
    val dayDate: String? = null,
    val startTime: LocalDateTime? = null,
    val endTime: LocalDateTime? = null,
    val stage: String? = null,
    val status: EventStatus = EventStatus.SCHEDULED,
    val replacedEventId: String? = null,
    val sources: List<DataSourceRef> = emptyList(),
) {
    val isAlarmEligible: Boolean
        get() = status != EventStatus.CANCELLED && startTime != null && endTime != null && endTime.isAfter(startTime)

    fun isAlarmSchedulableNow(
        reminderMinutes: Int,
        clock: Clock = Clock.system(FESTIVAL_ZONE),
        isArchivedYear: Boolean = false,
    ): Boolean {
        if (isArchivedYear || reminderMinutes == -1 || !isAlarmEligible || startTime == null) return false
        val triggerTimeEpochMilli = startTime.atZone(FESTIVAL_ZONE).toInstant().toEpochMilli() - (reminderMinutes * 60 * 1000L)
        return triggerTimeEpochMilli > clock.millis()
    }
}

enum class ProgramStatus {
    ANNOUNCED,
    PARTIALLY_SCHEDULED,
    FULL_RUNNING_ORDER,
    ARCHIVED
}

data class FestivalYearData(
    val festivalId: String,
    val year: Int,
    val name: String,
    val startDate: String? = null,
    val endDate: String? = null,
    val timeZone: String = "Europe/Berlin",
    val programStatus: ProgramStatus = ProgramStatus.ANNOUNCED,
    val bandIds: List<String> = emptyList(),
    val eventIds: List<String> = emptyList(),
    val themePresetId: String? = null,
    val dataVersion: Int = 1,
    val publishedAt: String? = null,
    val sources: List<DataSourceRef> = emptyList(),
)

data class ColorSet(
    val background: String,
    val surface: String,
    val primaryText: String,
    val secondaryText: String,
    val accent: String,
    val warning: String,
    val error: String,
)

data class ThemePreset(
    val themeId: String,
    val name: String,
    val festivalYearRef: Int? = null,
    val lightColors: ColorSet,
    val darkColors: ColorSet,
) {
    companion object {
        val DEFAULT_ROCKHARZ = ThemePreset(
            themeId = "theme_rockharz_default",
            name = "ROCKHARZ Standard",
            festivalYearRef = null,
            lightColors = ColorSet(
                background = "#F4F6F4",
                surface = "#FFFFFF",
                primaryText = "#1A241A",
                secondaryText = "#4A5D4A",
                accent = "#1B5E20",
                warning = "#A02000",
                error = "#B71C1C"
            ),
            darkColors = ColorSet(
                background = "#121812",
                surface = "#1E261E",
                primaryText = "#E8F0E8",
                secondaryText = "#A0B2A0",
                accent = "#66BB6A",
                warning = "#FFB74D",
                error = "#FF5252"
            )
        )
    }
}

enum class DarkThemeMode {
    SYSTEM,
    DARK,
    LIGHT
}

enum class ThemeSelectionMode {
    AUTOMATIC,
    MANUAL_PRESET,
    CUSTOM_COLORS
}

data class UserThemeSettings(
    val selectionMode: ThemeSelectionMode = ThemeSelectionMode.AUTOMATIC,
    val manualPresetId: String? = null,
    val manualPresetSnapshot: ThemePreset? = null,
    val customLightColors: ColorSet? = null,
    val customDarkColors: ColorSet? = null,
    val darkThemeMode: DarkThemeMode = DarkThemeMode.SYSTEM,
)

object UserThemeSettingsSerializer {
    fun toJson(settings: UserThemeSettings): String {
        val root = org.json.JSONObject()
        root.put("selectionMode", settings.selectionMode.name)
        if (settings.manualPresetId != null) root.put("manualPresetId", settings.manualPresetId)
        if (settings.manualPresetSnapshot != null) {
            root.put("manualPresetSnapshot", themePresetToJson(settings.manualPresetSnapshot))
        }
        if (settings.customLightColors != null) {
            root.put("customLightColors", colorSetToJson(settings.customLightColors))
        }
        if (settings.customDarkColors != null) {
            root.put("customDarkColors", colorSetToJson(settings.customDarkColors))
        }
        root.put("darkThemeMode", settings.darkThemeMode.name)
        return root.toString(2)
    }

    fun fromJson(jsonString: String): UserThemeSettings {
        val root = org.json.JSONObject(jsonString)
        val selectionMode = ThemeSelectionMode.valueOf(root.getString("selectionMode"))
        val manualPresetId = if (root.has("manualPresetId") && !root.isNull("manualPresetId")) root.getString("manualPresetId") else null
        val manualPresetSnapshot = if (root.has("manualPresetSnapshot") && !root.isNull("manualPresetSnapshot")) {
            jsonToThemePreset(root.getJSONObject("manualPresetSnapshot"))
        } else null
        val customLightColors = if (root.has("customLightColors") && !root.isNull("customLightColors")) {
            jsonToColorSet(root.getJSONObject("customLightColors"))
        } else null
        val customDarkColors = if (root.has("customDarkColors") && !root.isNull("customDarkColors")) {
            jsonToColorSet(root.getJSONObject("customDarkColors"))
        } else null
        val darkThemeMode = DarkThemeMode.valueOf(root.optString("darkThemeMode", "SYSTEM"))

        return UserThemeSettings(
            selectionMode = selectionMode,
            manualPresetId = manualPresetId,
            manualPresetSnapshot = manualPresetSnapshot,
            customLightColors = customLightColors,
            customDarkColors = customDarkColors,
            darkThemeMode = darkThemeMode
        )
    }

    private fun colorSetToJson(colors: ColorSet): org.json.JSONObject {
        return org.json.JSONObject().apply {
            put("background", colors.background)
            put("surface", colors.surface)
            put("primaryText", colors.primaryText)
            put("secondaryText", colors.secondaryText)
            put("accent", colors.accent)
            put("warning", colors.warning)
            put("error", colors.error)
        }
    }

    private fun jsonToColorSet(obj: org.json.JSONObject): ColorSet {
        return ColorSet(
            background = obj.getString("background"),
            surface = obj.getString("surface"),
            primaryText = obj.getString("primaryText"),
            secondaryText = obj.getString("secondaryText"),
            accent = obj.getString("accent"),
            warning = obj.getString("warning"),
            error = obj.getString("error")
        )
    }

    private fun themePresetToJson(preset: ThemePreset): org.json.JSONObject {
        return org.json.JSONObject().apply {
            put("themeId", preset.themeId)
            put("name", preset.name)
            if (preset.festivalYearRef != null) put("festivalYearRef", preset.festivalYearRef)
            put("lightColors", colorSetToJson(preset.lightColors))
            put("darkColors", colorSetToJson(preset.darkColors))
        }
    }

    private fun jsonToThemePreset(obj: org.json.JSONObject): ThemePreset {
        return ThemePreset(
            themeId = obj.getString("themeId"),
            name = obj.getString("name"),
            festivalYearRef = if (obj.has("festivalYearRef") && !obj.isNull("festivalYearRef")) obj.getInt("festivalYearRef") else null,
            lightColors = jsonToColorSet(obj.getJSONObject("lightColors")),
            darkColors = jsonToColorSet(obj.getJSONObject("darkColors"))
        )
    }
}

enum class ChangeType {
    NEW_BAND,
    BAND_CANCELLED,
    REPLACEMENT_BAND,
    DAY_SHIFT,
    TIME_SHIFT,
    STAGE_SHIFT,
    NEW_SIGNING,
    CANCELLED_SIGNING,
    FESTIVAL_DATE_CHANGE,
    PROGRAM_STATUS_CHANGE
}

data class ChangeLogEntry(
    val changeId: String,
    val festivalId: String,
    val dataVersion: Int,
    val timestamp: String,
    val type: ChangeType,
    val bandId: String? = null,
    val eventId: String? = null,
    val oldValue: String? = null,
    val newValue: String? = null,
    val source: DataSourceRef? = null,
)

data class ManifestFestivalYear(
    val festivalId: String,
    val year: Int,
    val dataVersion: Int,
    val dataUrl: String,
    val checksumSha256: String? = null,
)

data class FestivalManifest(
    val schemaVersion: Int = 1,
    val latestYear: Int = 2027,
    val years: List<ManifestFestivalYear> = emptyList(),
)

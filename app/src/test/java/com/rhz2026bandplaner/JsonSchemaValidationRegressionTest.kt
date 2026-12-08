package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.CentralIdRegistry
import com.rhz2026bandplaner.data.JsonSchemaValidator
import com.rhz2026bandplaner.data.Legacy2026IdentitySeed
import com.rhz2026bandplaner.data.SchemaType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonSchemaValidationRegressionTest {

    // --- 1. MANIFEST TESTS ---

    @Test
    fun testManifest_validManifest_isAccepted() {
        val validManifestJson = """
            {
              "schemaVersion": 1,
              "latestYear": 2027,
              "years": [
                {
                  "festivalId": "rhz-2026",
                  "year": 2026,
                  "dataVersion": 1,
                  "dataUrl": "festival_2026.json",
                  "checksumSha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
                }
              ]
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(validManifestJson, SchemaType.MANIFEST)
        assertTrue("Valid Manifest JSON must be accepted by schema validator: ${result.errors}", result.isValid)
    }

    @Test
    fun testManifest_missingRequiredFields_isRejected() {
        val missingFieldsJson = """
            {
              "schemaVersion": 1
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(missingFieldsJson, SchemaType.MANIFEST)
        assertFalse("Manifest missing required fields 'latestYear' and 'years' must be rejected", result.isValid)
    }

    @Test
    fun testManifest_schemaVersion999_isRejected() {
        val unsupportedVersionJson = """
            {
              "schemaVersion": 999,
              "latestYear": 2026,
              "years": []
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(unsupportedVersionJson, SchemaType.MANIFEST)
        assertFalse("Manifest with schemaVersion 999 must be rejected", result.isValid)
    }

    @Test
    fun testManifest_missingChecksumSha256_isRejected() {
        val missingChecksumJson = """
            {
              "schemaVersion": 1,
              "latestYear": 2026,
              "years": [
                {
                  "festivalId": "rhz-2026",
                  "year": 2026,
                  "dataVersion": 1,
                  "dataUrl": "festival_2026.json"
                }
              ]
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(missingChecksumJson, SchemaType.MANIFEST)
        assertFalse("Manifest years entry missing mandatory checksumSha256 must be rejected", result.isValid)
    }

    @Test
    fun testManifest_nullChecksumSha256_isRejected() {
        val nullChecksumJson = """
            {
              "schemaVersion": 1,
              "latestYear": 2026,
              "years": [
                {
                  "festivalId": "rhz-2026",
                  "year": 2026,
                  "dataVersion": 1,
                  "dataUrl": "festival_2026.json",
                  "checksumSha256": null
                }
              ]
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(nullChecksumJson, SchemaType.MANIFEST)
        assertFalse("Manifest years entry with null checksumSha256 must be rejected", result.isValid)
    }

    @Test
    fun testManifest_invalidDataTypes_isRejected() {
        val stringTypeForYearJson = """
            {
              "schemaVersion": 1,
              "latestYear": "2027",
              "years": []
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(stringTypeForYearJson, SchemaType.MANIFEST)
        assertFalse("Manifest with string '2027' instead of integer year must be rejected without type coercion", result.isValid)
    }

    @Test
    fun testManifest_checksumInvalidLength_isRejected() {
        val invalidChecksumLengthJson = """
            {
              "schemaVersion": 1,
              "latestYear": 2026,
              "years": [
                {
                  "festivalId": "rhz-2026",
                  "year": 2026,
                  "dataVersion": 1,
                  "dataUrl": "festival_2026.json",
                  "checksumSha256": "12345"
                }
              ]
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(invalidChecksumLengthJson, SchemaType.MANIFEST)
        assertFalse("Manifest entry with checksumSha256 not matching 64 hex chars must be rejected", result.isValid)
    }

    @Test
    fun testManifest_checksumInvalidChars_isRejected() {
        val invalidChecksumCharsJson = """
            {
              "schemaVersion": 1,
              "latestYear": 2026,
              "years": [
                {
                  "festivalId": "rhz-2026",
                  "year": 2026,
                  "dataVersion": 1,
                  "dataUrl": "festival_2026.json",
                  "checksumSha256": "ZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZ"
                }
              ]
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(invalidChecksumCharsJson, SchemaType.MANIFEST)
        assertFalse("Manifest entry with non-hex checksumSha256 must be rejected", result.isValid)
    }

    @Test
    fun testManifest_invalidDataVersionZero_isRejected() {
        val invalidDataVersionJson = """
            {
              "schemaVersion": 1,
              "latestYear": 2026,
              "years": [
                {
                  "festivalId": "rhz-2026",
                  "year": 2026,
                  "dataVersion": 0,
                  "dataUrl": "festival_2026.json",
                  "checksumSha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
                }
              ]
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(invalidDataVersionJson, SchemaType.MANIFEST)
        assertFalse("Manifest entry with dataVersion < 1 must be rejected", result.isValid)
    }

    @Test
    fun testManifest_unexpectedProperties_isRejected() {
        val unexpectedPropsJson = """
            {
              "schemaVersion": 1,
              "latestYear": 2026,
              "years": [],
              "unexpectedProperty": "unlawful_value"
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(unexpectedPropsJson, SchemaType.MANIFEST)
        assertFalse("Manifest with unexpected properties must be rejected", result.isValid)
    }

    // --- 2. BANDS CATALOG TESTS ---

    @Test
    fun testBands_validCatalog_isAccepted() {
        val validBandsJson = """
            [
              {
                "bandId": "band_heavysaurus",
                "name": "Heavysaurus",
                "country": "Finnland",
                "countryCode": "FI",
                "foundedYear": 2009,
                "genre": "Dino Metal",
                "alternativeNames": ["Heavysaurus Finland"],
                "subgenres": ["Heavy Metal", "Children Metal"],
                "description": "Dino Metal Band für Kinder",
                "trivia": "Tragen Dinokostüme auf der Bühne",
                "spotifyUrl": "https://open.spotify.com/artist/12345",
                "spotifyId": "12345",
                "musicBrainzId": "mb-123",
                "wikidataId": "wd-123",
                "logoUrl": "https://example.com/logo.png",
                "images": [
                  {
                    "imageId": "img_001",
                    "imageType": "PHOTO",
                    "url": "https://example.com/photo.jpg",
                    "caption": "Live 2026",
                    "author": "Foto-Studio",
                    "license": {
                      "licenseName": "CC-BY-4.0",
                      "spdxId": "CC-BY-4.0",
                      "url": "https://creativecommons.org/licenses/by/4.0/"
                    }
                  }
                ],
                "sources": [
                  {
                    "sourceId": "src_001",
                    "sourceName": "Festival Offiziell",
                    "url": "https://example.com/band"
                  }
                ]
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(validBandsJson, SchemaType.BANDS)
        assertTrue("Valid bands catalog JSON must be accepted: ${result.errors}", result.isValid)
    }

    @Test
    fun testBands_missingNameOrBandId_isRejected() {
        val missingNameJson = """
            [
              {
                "bandId": "band_heavysaurus"
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(missingNameJson, SchemaType.BANDS)
        assertFalse("Band missing 'name' field must be rejected by schema", result.isValid)
    }

    @Test
    fun testBands_emptyBandId_isRejected() {
        val emptyBandIdJson = """
            [
              {
                "bandId": "",
                "name": "Heavysaurus"
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(emptyBandIdJson, SchemaType.BANDS)
        assertFalse("Band with empty bandId must be rejected", result.isValid)
    }

    @Test
    fun testBands_whitespaceOnlyBandId_isRejected() {
        val whitespaceBandIdJson = """
            [
              {
                "bandId": "   ",
                "name": "Heavysaurus"
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(whitespaceBandIdJson, SchemaType.BANDS)
        assertFalse("Band with whitespace-only bandId must be rejected", result.isValid)
    }

    @Test
    fun testBands_emptyName_isRejected() {
        val emptyNameJson = """
            [
              {
                "bandId": "band_heavysaurus",
                "name": ""
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(emptyNameJson, SchemaType.BANDS)
        assertFalse("Band with empty name string must be rejected", result.isValid)
    }

    @Test
    fun testBands_invalidCountryCodePattern_isRejected() {
        val invalidCountryCodeJson = """
            [
              {
                "bandId": "band_heavysaurus",
                "name": "Heavysaurus",
                "countryCode": "FINLAND"
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(invalidCountryCodeJson, SchemaType.BANDS)
        assertFalse("Band with invalid countryCode 'FINLAND' (not 2 uppercase ISO letters) must be rejected", result.isValid)
    }

    @Test
    fun testBands_stringFoundedYear_isRejected() {
        val stringFoundedYearJson = """
            [
              {
                "bandId": "band_heavysaurus",
                "name": "Heavysaurus",
                "foundedYear": "2009"
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(stringFoundedYearJson, SchemaType.BANDS)
        assertFalse("Band with string '2009' instead of integer foundedYear must be rejected", result.isValid)
    }

    @Test
    fun testBands_validOptionalNulls_isAccepted() {
        val optionalNullsJson = """
            [
              {
                "bandId": "band_heavysaurus",
                "name": "Heavysaurus",
                "country": null,
                "countryCode": null,
                "foundedYear": null,
                "description": null
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(optionalNullsJson, SchemaType.BANDS)
        assertTrue("Band with valid nulls for optional fields must be accepted: ${result.errors}", result.isValid)
    }

    @Test
    fun testBands_malformedImageObjects_isRejected() {
        val malformedImagesJson = """
            [
              {
                "bandId": "band_heavysaurus",
                "name": "Heavysaurus",
                "images": ["not_an_image_object"]
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(malformedImagesJson, SchemaType.BANDS)
        assertFalse("Band with string item in images array must be rejected", result.isValid)
    }

    @Test
    fun testBands_unexpectedPropInImage_isRejected() {
        val extraPropInImageJson = """
            [
              {
                "bandId": "band_heavysaurus",
                "name": "Heavysaurus",
                "images": [
                  {
                    "imageId": "img_001",
                    "url": "https://example.com/photo.jpg",
                    "unexpectedKey": "unlawful"
                  }
                ]
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(extraPropInImageJson, SchemaType.BANDS)
        assertFalse("Band image item with unexpected property must be rejected", result.isValid)
    }

    // --- 3. FESTIVAL YEAR TESTS ---

    @Test
    fun testFestivalYear_validData_isAccepted() {
        val validYearJson = """
            {
              "festivalId": "rhz-2026",
              "year": 2026,
              "name": "ROCKHARZ 2026",
              "startDate": "2026-07-01",
              "endDate": "2026-07-04",
              "timeZone": "Europe/Berlin",
              "programStatus": "FULL_RUNNING_ORDER",
              "bandIds": ["band_heavysaurus"],
              "eventIds": ["evt_rhz_2026_band_heavysaurus_live_1"],
              "dataVersion": 1,
              "events": [
                {
                  "eventId": "evt_rhz_2026_band_heavysaurus_live_1",
                  "bandId": "band_heavysaurus",
                  "festivalId": "rhz-2026",
                  "type": "BAND",
                  "dayDate": "2026-07-01",
                  "startTime": "2026-07-01T15:30:00",
                  "endTime": "2026-07-01T16:15:00",
                  "stage": "Dark Stage",
                  "status": "SCHEDULED"
                }
              ]
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(validYearJson, SchemaType.FESTIVAL_YEAR)
        assertTrue("Valid FestivalYearData JSON with LocalDateTime ISO strings must be accepted: ${result.errors}", result.isValid)
    }

    @Test
    fun testFestivalYear_earlyAnnouncedWithoutTimesOrStage_isAccepted() {
        val earlyAnnouncedJson = """
            {
              "festivalId": "rhz-2027",
              "year": 2027,
              "name": "ROCKHARZ 2027",
              "startDate": "2027-07-07",
              "endDate": "2027-07-10",
              "timeZone": "Europe/Berlin",
              "programStatus": "ANNOUNCED",
              "bandIds": ["band_heavysaurus"],
              "eventIds": ["evt_rhz_2027_band_heavysaurus_live_1"],
              "dataVersion": 1,
              "events": [
                {
                  "eventId": "evt_rhz_2027_band_heavysaurus_live_1",
                  "bandId": "band_heavysaurus",
                  "festivalId": "rhz-2027",
                  "type": "BAND",
                  "dayDate": null,
                  "startTime": null,
                  "endTime": null,
                  "stage": null,
                  "status": "ANNOUNCED"
                }
              ]
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(earlyAnnouncedJson, SchemaType.FESTIVAL_YEAR)
        assertTrue("Early ANNOUNCED event without times or stage must be accepted by schema: ${result.errors}", result.isValid)
    }

    @Test
    fun testFestivalYear_invalidProgramStatusEnum_isRejected() {
        val invalidStatusJson = """
            {
              "festivalId": "rhz-2026",
              "year": 2026,
              "name": "ROCKHARZ 2026",
              "timeZone": "Europe/Berlin",
              "programStatus": "UNKNOWN_STATUS",
              "bandIds": [],
              "eventIds": [],
              "events": [],
              "dataVersion": 1
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(invalidStatusJson, SchemaType.FESTIVAL_YEAR)
        assertFalse("FestivalYearData with invalid programStatus 'UNKNOWN_STATUS' must be rejected", result.isValid)
    }

    @Test
    fun testFestivalYear_invalidEventTypeEnum_isRejected() {
        val invalidTypeJson = """
            {
              "festivalId": "rhz-2026",
              "year": 2026,
              "name": "ROCKHARZ 2026",
              "timeZone": "Europe/Berlin",
              "programStatus": "FULL_RUNNING_ORDER",
              "bandIds": [],
              "eventIds": [],
              "dataVersion": 1,
              "events": [
                {
                  "eventId": "evt_rhz_2026_band_heavysaurus_live_1",
                  "bandId": "band_heavysaurus",
                  "festivalId": "rhz-2026",
                  "type": "INVALID_EVENT_TYPE",
                  "status": "SCHEDULED"
                }
              ]
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(invalidTypeJson, SchemaType.FESTIVAL_YEAR)
        assertFalse("FestivalEvent item with invalid type enum 'INVALID_EVENT_TYPE' must be rejected", result.isValid)
    }

    @Test
    fun testFestivalYear_invalidDateFormat_isRejected() {
        val invalidDateJson = """
            {
              "festivalId": "rhz-2026",
              "year": 2026,
              "name": "ROCKHARZ 2026",
              "startDate": "01.07.2026",
              "timeZone": "Europe/Berlin",
              "programStatus": "ANNOUNCED",
              "bandIds": [],
              "eventIds": [],
              "events": [],
              "dataVersion": 1
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(invalidDateJson, SchemaType.FESTIVAL_YEAR)
        assertFalse("FestivalYearData with German date format '01.07.2026' instead of YYYY-MM-DD must be rejected", result.isValid)
    }

    @Test
    fun testFestivalYear_impossibleCalendarDate_isRejected() {
        val impossibleDateJson = """
            {
              "festivalId": "rhz-2027",
              "year": 2027,
              "name": "ROCKHARZ 2027",
              "startDate": "2027-02-30",
              "timeZone": "Europe/Berlin",
              "programStatus": "ANNOUNCED",
              "bandIds": [],
              "eventIds": [],
              "events": [],
              "dataVersion": 1
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(impossibleDateJson, SchemaType.FESTIVAL_YEAR)
        assertFalse("FestivalYearData with impossible date '2027-02-30' must be rejected", result.isValid)
    }

    @Test
    fun testFestivalYear_invalidTimeString_isRejected() {
        val invalidTimeStringJson = """
            {
              "festivalId": "rhz-2026",
              "year": 2026,
              "name": "ROCKHARZ 2026",
              "timeZone": "Europe/Berlin",
              "programStatus": "FULL_RUNNING_ORDER",
              "bandIds": [],
              "eventIds": [],
              "dataVersion": 1,
              "events": [
                {
                  "eventId": "evt_rhz_2026_band_heavysaurus_live_1",
                  "bandId": "band_heavysaurus",
                  "festivalId": "rhz-2026",
                  "type": "BAND",
                  "startTime": "25:70:00",
                  "status": "SCHEDULED"
                }
              ]
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(invalidTimeStringJson, SchemaType.FESTIVAL_YEAR)
        assertFalse("FestivalEvent with malformed startTime string '25:70:00' must be rejected", result.isValid)
    }

    @Test
    fun testFestivalYear_disallowedUtcOffsetInLocalTime_isRejected() {
        val utcOffsetTimeJson = """
            {
              "festivalId": "rhz-2026",
              "year": 2026,
              "name": "ROCKHARZ 2026",
              "timeZone": "Europe/Berlin",
              "programStatus": "FULL_RUNNING_ORDER",
              "bandIds": [],
              "eventIds": [],
              "dataVersion": 1,
              "events": [
                {
                  "eventId": "evt_rhz_2026_band_heavysaurus_live_1",
                  "bandId": "band_heavysaurus",
                  "festivalId": "rhz-2026",
                  "type": "BAND",
                  "startTime": "2026-07-01T15:30:00+02:00",
                  "status": "SCHEDULED"
                }
              ]
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(utcOffsetTimeJson, SchemaType.FESTIVAL_YEAR)
        assertFalse("FestivalEvent with trailing UTC offset in local startTime string must be rejected", result.isValid)
    }

    // --- 4. THEMES TESTS ---

    @Test
    fun testThemes_validThemeList_isAccepted() {
        val validThemeJson = """
            [
              {
                "themeId": "theme_rockharz_2026",
                "name": "ROCKHARZ 2026 Theme",
                "festivalYearRef": 2026,
                "lightColors": {
                  "background": "#FFFFFF",
                  "surface": "#F5F5F5",
                  "primaryText": "#000000",
                  "secondaryText": "#666666",
                  "accent": "#FF5722",
                  "warning": "#FFC107",
                  "error": "#F44336"
                },
                "darkColors": {
                  "background": "#121212",
                  "surface": "#1E1E1E",
                  "primaryText": "#FFFFFF",
                  "secondaryText": "#AAAAAA",
                  "accent": "#FF7043",
                  "warning": "#FFD54F",
                  "error": "#E57373"
                }
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(validThemeJson, SchemaType.THEMES)
        assertTrue("Valid Themes JSON must be accepted: ${result.errors}", result.isValid)
    }

    @Test
    fun testThemes_invalidHexColorString_isRejected() {
        val invalidHexColorJson = """
            [
              {
                "themeId": "theme_rockharz_2026",
                "name": "ROCKHARZ 2026 Theme",
                "lightColors": {
                  "background": "INVALID_HEX",
                  "surface": "#F5F5F5",
                  "primaryText": "#000000",
                  "secondaryText": "#666666",
                  "accent": "#FF5722",
                  "warning": "#FFC107",
                  "error": "#F44336"
                },
                "darkColors": {
                  "background": "#121212",
                  "surface": "#1E1E1E",
                  "primaryText": "#FFFFFF",
                  "secondaryText": "#AAAAAA",
                  "accent": "#FF7043",
                  "warning": "#FFD54F",
                  "error": "#E57373"
                }
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(invalidHexColorJson, SchemaType.THEMES)
        assertFalse("Theme color with invalid hex string 'INVALID_HEX' must be rejected", result.isValid)
    }

    @Test
    fun testThemes_numberForColorString_isRejected() {
        val numberForColorJson = """
            [
              {
                "themeId": "theme_rockharz_2026",
                "name": "ROCKHARZ 2026 Theme",
                "lightColors": {
                  "background": 123456,
                  "surface": "#F5F5F5",
                  "primaryText": "#000000",
                  "secondaryText": "#666666",
                  "accent": "#FF5722",
                  "warning": "#FFC107",
                  "error": "#F44336"
                },
                "darkColors": {
                  "background": "#121212",
                  "surface": "#1E1E1E",
                  "primaryText": "#FFFFFF",
                  "secondaryText": "#AAAAAA",
                  "accent": "#FF7043",
                  "warning": "#FFD54F",
                  "error": "#E57373"
                }
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(numberForColorJson, SchemaType.THEMES)
        assertFalse("Theme color with number instead of hex string must be rejected", result.isValid)
    }

    @Test
    fun testThemes_stringFestivalYearRef_isRejected() {
        val stringYearRefJson = """
            [
              {
                "themeId": "theme_rockharz_2026",
                "name": "ROCKHARZ 2026 Theme",
                "festivalYearRef": "2026",
                "lightColors": {
                  "background": "#FFFFFF",
                  "surface": "#F5F5F5",
                  "primaryText": "#000000",
                  "secondaryText": "#666666",
                  "accent": "#FF5722",
                  "warning": "#FFC107",
                  "error": "#F44336"
                },
                "darkColors": {
                  "background": "#121212",
                  "surface": "#1E1E1E",
                  "primaryText": "#FFFFFF",
                  "secondaryText": "#AAAAAA",
                  "accent": "#FF7043",
                  "warning": "#FFD54F",
                  "error": "#E57373"
                }
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(stringYearRefJson, SchemaType.THEMES)
        assertFalse("Theme with string '2026' for festivalYearRef must be rejected", result.isValid)
    }

    @Test
    fun testThemes_missingRequiredColorField_isRejected() {
        val missingColorJson = """
            [
              {
                "themeId": "theme_rockharz_2026",
                "name": "ROCKHARZ 2026 Theme",
                "lightColors": {
                  "background": "#FFFFFF"
                },
                "darkColors": {
                  "background": "#121212"
                }
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(missingColorJson, SchemaType.THEMES)
        assertFalse("Theme with missing required color keys (surface, primaryText, accent...) must be rejected", result.isValid)
    }

    // --- 5. CHANGELOG TESTS ---

    @Test
    fun testChangelog_validChangelog_isAccepted() {
        val validChangelogJson = """
            [
              {
                "changeId": "chg_001",
                "festivalId": "rhz-2027",
                "dataVersion": 2,
                "timestamp": "2026-12-07T12:00:00Z",
                "type": "NEW_BAND",
                "bandId": "band_heavysaurus",
                "newValue": "Heavysaurus"
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(validChangelogJson, SchemaType.CHANGELOG)
        assertTrue("Valid Changelog JSON must be accepted: ${result.errors}", result.isValid)
    }

    @Test
    fun testChangelog_timestampWithoutTimezone_isRejected() {
        val timestampNoTzJson = """
            [
              {
                "changeId": "chg_001",
                "festivalId": "rhz-2027",
                "dataVersion": 2,
                "timestamp": "2026-12-07T12:00:00",
                "type": "NEW_BAND"
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(timestampNoTzJson, SchemaType.CHANGELOG)
        assertFalse("Changelog timestamp missing required timezone info (e.g. Z or +01:00) must be rejected", result.isValid)
    }

    @Test
    fun testChangelog_invalidTimestamp_isRejected() {
        val invalidTimestampJson = """
            [
              {
                "changeId": "chg_001",
                "festivalId": "rhz-2027",
                "dataVersion": 2,
                "timestamp": "INVALID_TIMESTAMP",
                "type": "NEW_BAND"
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(invalidTimestampJson, SchemaType.CHANGELOG)
        assertFalse("Changelog entry with invalid timestamp string 'INVALID_TIMESTAMP' must be rejected", result.isValid)
    }

    @Test
    fun testChangelog_invalidChangeTypeEnum_isRejected() {
        val invalidTypeJson = """
            [
              {
                "changeId": "chg_001",
                "festivalId": "rhz-2027",
                "dataVersion": 2,
                "timestamp": "2026-12-07T12:00:00Z",
                "type": "INVALID_CHANGE_TYPE"
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(invalidTypeJson, SchemaType.CHANGELOG)
        assertFalse("Changelog entry with invalid type 'INVALID_CHANGE_TYPE' must be rejected", result.isValid)
    }

    // --- 6. ID-REGISTRY TESTS & SERIALIZATION ANALYSIS ---

    @Test
    fun testIdRegistry_actualCentralRegistrySerialization() {
        val registry = Legacy2026IdentitySeed.createCentralIdRegistry()
        val registryJson = registry.toJsonString()

        val result = JsonSchemaValidator.validate(registryJson, SchemaType.ID_REGISTRY)

        assertTrue(
            "Actual CentralIdRegistry.toJsonString() must be accepted by id_registry.schema.json: ${result.errors}",
            result.isValid
        )
    }

    @Test
    fun testIdRegistry_oldMapStructure_isRejected() {
        val oldMapJson = """
            {
              "version": 1,
              "bandIdRegistry": {
                "band_heavysaurus": "Heavysaurus"
              },
              "eventIdRegistry": {}
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(oldMapJson, SchemaType.ID_REGISTRY)
        assertFalse("Old map structure (bandIdRegistry/eventIdRegistry) must be rejected by id_registry.schema.json", result.isValid)
    }

    @Test
    fun testIdRegistry_unsupportedVersion_isRejected() {
        val registryJson = """
            {
              "version": 2,
              "bands": [],
              "events": []
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(registryJson, SchemaType.ID_REGISTRY)
        assertFalse("Registry with unsupported version 2 must be rejected", result.isValid)
    }

    @Test
    fun testIdRegistry_stringVersion_isRejected() {
        val stringVersionJson = """
            {
              "version": "1",
              "bands": [],
              "events": []
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(stringVersionJson, SchemaType.ID_REGISTRY)
        assertFalse("Registry with string '1' instead of integer version must be rejected", result.isValid)
    }

    @Test
    fun testIdRegistry_slotIndexZero_isRejected() {
        val slotIndexZeroJson = """
            {
              "version": 1,
              "bands": [
                {
                  "bandId": "band_heavysaurus",
                  "canonicalName": "Heavysaurus",
                  "knownAliases": ["Heavysaurus"],
                  "requiresManualReview": false
                }
              ],
              "events": [
                {
                  "eventId": "evt_rhz_2026_band_heavysaurus_live_1",
                  "festivalId": "rhz-2026",
                  "bandId": "band_heavysaurus",
                  "type": "BAND",
                  "slotIndex": 0
                }
              ]
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(slotIndexZeroJson, SchemaType.ID_REGISTRY)
        assertFalse("Registry event with slotIndex 0 must be rejected", result.isValid)
    }

    // --- 7. JSON PARSER SECURITY TESTS ---

    @Test
    fun testSecurity_malformedJsonSyntax_isRejected() {
        val malformedJson = "{ \"festivalId\": \"rhz-2026\", "

        val result = JsonSchemaValidator.validate(malformedJson, SchemaType.FESTIVAL_YEAR)
        assertFalse("Malformed JSON syntax must be rejected", result.isValid)
    }

    @Test
    fun testSecurity_plainTextRoot_isRejected() {
        val plainText = "NOT_A_JSON_OBJECT"

        val result = JsonSchemaValidator.validate(plainText, SchemaType.FESTIVAL_YEAR)
        assertFalse("Plain text input must be rejected as invalid JSON root structure", result.isValid)
    }

    @Test
    fun testSecurity_duplicateKeysAtRootLevel_isRejected() {
        val duplicateKeysJson = """
            {
              "festivalId": "rhz-2026",
              "festivalId": "rhz-2027",
              "year": 2026,
              "name": "ROCKHARZ 2026",
              "timeZone": "Europe/Berlin",
              "programStatus": "ANNOUNCED",
              "bandIds": [],
              "eventIds": [],
              "events": [],
              "dataVersion": 1
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(duplicateKeysJson, SchemaType.FESTIVAL_YEAR)
        assertFalse("JSON payload with duplicate root property keys must be rejected", result.isValid)
    }

    @Test
    fun testSecurity_duplicateKeysInNestedObjects_isRejected() {
        val duplicateNestedKeysJson = """
            [
              {
                "themeId": "theme_rockharz_2026",
                "name": "ROCKHARZ 2026 Theme",
                "lightColors": {
                  "background": "#FFFFFF",
                  "background": "#000000",
                  "surface": "#F5F5F5",
                  "primaryText": "#000000",
                  "secondaryText": "#666666",
                  "accent": "#FF5722",
                  "warning": "#FFC107",
                  "error": "#F44336"
                },
                "darkColors": {
                  "background": "#121212",
                  "surface": "#1E1E1E",
                  "primaryText": "#FFFFFF",
                  "secondaryText": "#AAAAAA",
                  "accent": "#FF7043",
                  "warning": "#FFD54F",
                  "error": "#E57373"
                }
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(duplicateNestedKeysJson, SchemaType.THEMES)
        assertFalse("JSON payload with duplicate keys in nested objects must be rejected", result.isValid)
    }

    @Test
    fun testSecurity_additionalJsonContentAfterDocument_isRejected() {
        val jsonWithTrailingDoc = """
            {
              "schemaVersion": 1,
              "latestYear": 2026,
              "years": []
            }
            {
              "extra": "document"
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(jsonWithTrailingDoc, SchemaType.MANIFEST)
        assertFalse("JSON string with trailing second JSON document must be rejected", result.isValid)
    }

    @Test
    fun testSecurity_additionalNonJsonTrailingText_isRejected() {
        val jsonWithTrailingText = """
            {
              "schemaVersion": 1,
              "latestYear": 2026,
              "years": []
            }
            extra trailing text after json
        """.trimIndent()

        val result = JsonSchemaValidator.validate(jsonWithTrailingText, SchemaType.MANIFEST)
        assertFalse("JSON string with non-JSON trailing text must be rejected", result.isValid)
    }

    @Test
    fun testSecurity_nullValueInNonNullableField_isRejected() {
        val nullFestivalIdJson = """
            {
              "festivalId": null,
              "year": 2026,
              "name": "ROCKHARZ 2026",
              "timeZone": "Europe/Berlin",
              "programStatus": "ANNOUNCED",
              "bandIds": [],
              "eventIds": [],
              "events": [],
              "dataVersion": 1
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(nullFestivalIdJson, SchemaType.FESTIVAL_YEAR)
        assertFalse("Null in non-nullable field 'festivalId' must be rejected", result.isValid)
    }
}

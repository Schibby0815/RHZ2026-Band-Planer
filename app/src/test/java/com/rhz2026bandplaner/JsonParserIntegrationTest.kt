package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.ChangeType
import com.rhz2026bandplaner.data.EventStatus
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.ImageType
import com.rhz2026bandplaner.data.JsonDataParserValidator
import com.rhz2026bandplaner.data.JsonSchemaValidator
import com.rhz2026bandplaner.data.ProgramStatus
import com.rhz2026bandplaner.data.SchemaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class JsonParserIntegrationTest {

    // --- POSITIVE DESERIALIZATION TESTS ---

    @Test
    fun testParseStrictManifest_valid_returnsFullyDeserializedManifest() {
        val json = """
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

        val manifest = JsonDataParserValidator.parseStrictManifest(json)
        assertEquals(1, manifest.schemaVersion)
        assertEquals(2027, manifest.latestYear)
        assertEquals(1, manifest.years.size)
        val yr = manifest.years[0]
        assertEquals("rhz-2026", yr.festivalId)
        assertEquals(2026, yr.year)
        assertEquals(1, yr.dataVersion)
        assertEquals("festival_2026.json", yr.dataUrl)
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", yr.checksumSha256)
    }

    @Test
    fun testParseStrictBands_completeRecord_returnsFullyDeserializedBands() {
        val json = """
            [
              {
                "bandId": "band_heavysaurus",
                "name": "Heavysaurus",
                "alternativeNames": ["Heavysaurus Finland"],
                "country": "Finnland",
                "countryCode": "FI",
                "foundedYear": 2009,
                "genre": "Dino Metal",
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
                    "sourceUrl": "https://example.com/source.jpg",
                    "checksum": "abc123hash",
                    "license": {
                      "licenseName": "CC-BY-4.0",
                      "spdxId": "CC-BY-4.0",
                      "url": "https://creativecommons.org/licenses/by/4.0/",
                      "attributionText": "Foto von Studio X"
                    }
                  }
                ],
                "sources": [
                  {
                    "sourceId": "src_001",
                    "sourceName": "Festival Offiziell",
                    "url": "https://example.com/band",
                    "fetchedAt": "2026-06-01T12:00:00Z",
                    "license": {
                      "licenseName": "Public Domain"
                    }
                  }
                ]
              }
            ]
        """.trimIndent()

        val bands = JsonDataParserValidator.parseStrictBands(json)
        assertEquals(1, bands.size)
        val b = bands[0]
        assertEquals("band_heavysaurus", b.bandId)
        assertEquals("Heavysaurus", b.name)
        assertEquals(listOf("Heavysaurus Finland"), b.alternativeNames)
        assertEquals("Finnland", b.country)
        assertEquals("FI", b.countryCode)
        assertEquals(Integer.valueOf(2009), b.foundedYear)
        assertEquals("Dino Metal", b.genre)
        assertEquals(listOf("Heavy Metal", "Children Metal"), b.subgenres)
        assertEquals("Dino Metal Band für Kinder", b.description)
        assertEquals("Tragen Dinokostüme auf der Bühne", b.trivia)
        assertEquals("https://open.spotify.com/artist/12345", b.spotifyUrl)
        assertEquals("12345", b.spotifyId)
        assertEquals("mb-123", b.musicBrainzId)
        assertEquals("wd-123", b.wikidataId)
        assertEquals("https://example.com/logo.png", b.logoUrl)

        assertEquals(1, b.images.size)
        val img = b.images[0]
        assertEquals("img_001", img.imageId)
        assertEquals(ImageType.PHOTO, img.imageType)
        assertEquals("https://example.com/photo.jpg", img.url)
        assertEquals("Live 2026", img.caption)
        assertEquals("Foto-Studio", img.author)
        assertEquals("https://example.com/source.jpg", img.sourceUrl)
        assertEquals("abc123hash", img.checksum)
        assertNotNull(img.license)
        assertEquals("CC-BY-4.0", img.license?.licenseName)
        assertEquals("CC-BY-4.0", img.license?.spdxId)
        assertEquals("https://creativecommons.org/licenses/by/4.0/", img.license?.url)
        assertEquals("Foto von Studio X", img.license?.attributionText)

        assertEquals(1, b.sources.size)
        val src = b.sources[0]
        assertEquals("src_001", src.sourceId)
        assertEquals("Festival Offiziell", src.sourceName)
        assertEquals("https://example.com/band", src.url)
        assertEquals("2026-06-01T12:00:00Z", src.fetchedAt)
        assertNotNull(src.license)
        assertEquals("Public Domain", src.license?.licenseName)
    }

    @Test
    fun testParseStrictFestivalYear_completeData_returnsDeserializedObjects() {
        val json = """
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
              "themePresetId": "theme_rockharz_2026",
              "dataVersion": 2,
              "publishedAt": "2026-06-01T10:00:00Z",
              "sources": [
                {
                  "sourceId": "src_year_01",
                  "sourceName": "ROCKHARZ Web"
                }
              ],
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
                  "status": "SCHEDULED",
                  "replacedEventId": null,
                  "sources": [
                    {
                      "sourceId": "src_evt_01",
                      "sourceName": "Running Order PDF"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val (yearData, events) = JsonDataParserValidator.parseStrictFestivalYearData(json)
        assertEquals("rhz-2026", yearData.festivalId)
        assertEquals(2026, yearData.year)
        assertEquals("ROCKHARZ 2026", yearData.name)
        assertEquals("2026-07-01", yearData.startDate)
        assertEquals("2026-07-04", yearData.endDate)
        assertEquals("Europe/Berlin", yearData.timeZone)
        assertEquals(ProgramStatus.FULL_RUNNING_ORDER, yearData.programStatus)
        assertEquals(listOf("band_heavysaurus"), yearData.bandIds)
        assertEquals(listOf("evt_rhz_2026_band_heavysaurus_live_1"), yearData.eventIds)
        assertEquals("theme_rockharz_2026", yearData.themePresetId)
        assertEquals(2, yearData.dataVersion)
        assertEquals("2026-06-01T10:00:00Z", yearData.publishedAt)
        assertEquals(1, yearData.sources.size)
        assertEquals("src_year_01", yearData.sources[0].sourceId)

        assertEquals(1, events.size)
        val e = events[0]
        assertEquals("evt_rhz_2026_band_heavysaurus_live_1", e.eventId)
        assertEquals("band_heavysaurus", e.bandId)
        assertEquals("rhz-2026", e.festivalId)
        assertEquals(EventType.BAND, e.type)
        assertEquals("2026-07-01", e.dayDate)
        assertEquals(LocalDateTime.of(2026, 7, 1, 15, 30), e.startTime)
        assertEquals(LocalDateTime.of(2026, 7, 1, 16, 15), e.endTime)
        assertEquals("Dark Stage", e.stage)
        assertEquals(EventStatus.SCHEDULED, e.status)
        assertNull(e.replacedEventId)
        assertEquals(1, e.sources.size)
        assertEquals("src_evt_01", e.sources[0].sourceId)
    }

    @Test
    fun testParseStrictFestivalYear_partiallyPublishedRunningOrder_returnsDeserializedObjects() {
        val json = """
            {
              "festivalId": "rhz-2026",
              "year": 2026,
              "name": "ROCKHARZ 2026",
              "timeZone": "Europe/Berlin",
              "programStatus": "PARTIALLY_SCHEDULED",
              "bandIds": ["band_heavysaurus", "band_soulbound"],
              "eventIds": ["evt_rhz_2026_band_heavysaurus_live_1", "evt_rhz_2026_band_soulbound_live_1"],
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
                },
                {
                  "eventId": "evt_rhz_2026_band_soulbound_live_1",
                  "bandId": "band_soulbound",
                  "festivalId": "rhz-2026",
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

        val (yearData, events) = JsonDataParserValidator.parseStrictFestivalYearData(json)
        assertEquals(ProgramStatus.PARTIALLY_SCHEDULED, yearData.programStatus)
        assertEquals(2, events.size)
        assertEquals(EventStatus.SCHEDULED, events[0].status)
        assertEquals(EventStatus.ANNOUNCED, events[1].status)
    }

    @Test
    fun testParseStrictFestivalYear_earlyAnnouncedWithoutTimes_returnsDeserializedObjects() {
        val json = """
            {
              "festivalId": "rhz-2027",
              "year": 2027,
              "name": "ROCKHARZ 2027",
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

        val (yearData, events) = JsonDataParserValidator.parseStrictFestivalYearData(json)
        assertEquals(ProgramStatus.ANNOUNCED, yearData.programStatus)
        assertEquals(1, events.size)
        val e = events[0]
        assertEquals(EventStatus.ANNOUNCED, e.status)
        assertNull(e.startTime)
        assertNull(e.endTime)
        assertNull(e.stage)
    }

    @Test
    fun testParseStrictFestivalYear_cancelledEventWithReplacement_returnsDeserializedObjects() {
        val json = """
            {
              "festivalId": "rhz-2026",
              "year": 2026,
              "name": "ROCKHARZ 2026",
              "timeZone": "Europe/Berlin",
              "programStatus": "FULL_RUNNING_ORDER",
              "bandIds": ["band_heavysaurus", "band_soulbound"],
              "eventIds": ["evt_rhz_2026_cancelled", "evt_rhz_2026_replacement"],
              "dataVersion": 1,
              "events": [
                {
                  "eventId": "evt_rhz_2026_cancelled",
                  "bandId": "band_heavysaurus",
                  "festivalId": "rhz-2026",
                  "type": "BAND",
                  "dayDate": "2026-07-02",
                  "startTime": "2026-07-02T18:00:00",
                  "endTime": "2026-07-02T19:00:00",
                  "stage": "Dark Stage",
                  "status": "CANCELLED",
                  "replacedEventId": "evt_rhz_2026_replacement"
                },
                {
                  "eventId": "evt_rhz_2026_replacement",
                  "bandId": "band_soulbound",
                  "festivalId": "rhz-2026",
                  "type": "BAND",
                  "dayDate": "2026-07-02",
                  "startTime": "2026-07-02T18:00:00",
                  "endTime": "2026-07-02T19:00:00",
                  "stage": "Dark Stage",
                  "status": "SCHEDULED"
                }
              ]
            }
        """.trimIndent()

        val (yearData, events) = JsonDataParserValidator.parseStrictFestivalYearData(json)
        assertNotNull(yearData)
        assertEquals(2, events.size)
        assertEquals(EventStatus.CANCELLED, events[0].status)
        assertEquals("evt_rhz_2026_replacement", events[0].replacedEventId)
    }

    @Test
    fun testParseStrictThemes_validPresets_returnsFullyDeserializedThemes() {
        val json = """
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

        val themes = JsonDataParserValidator.parseStrictThemes(json)
        assertEquals(1, themes.size)
        val t = themes[0]
        assertEquals("theme_rockharz_2026", t.themeId)
        assertEquals("ROCKHARZ 2026 Theme", t.name)
        assertEquals(Integer.valueOf(2026), t.festivalYearRef)
        assertEquals("#FFFFFF", t.lightColors.background)
        assertEquals("#F5F5F5", t.lightColors.surface)
        assertEquals("#000000", t.lightColors.primaryText)
        assertEquals("#666666", t.lightColors.secondaryText)
        assertEquals("#FF5722", t.lightColors.accent)
        assertEquals("#FFC107", t.lightColors.warning)
        assertEquals("#F44336", t.lightColors.error)

        assertEquals("#121212", t.darkColors.background)
        assertEquals("#1E1E1E", t.darkColors.surface)
        assertEquals("#FFFFFF", t.darkColors.primaryText)
        assertEquals("#AAAAAA", t.darkColors.secondaryText)
        assertEquals("#FF7043", t.darkColors.accent)
        assertEquals("#FFD54F", t.darkColors.warning)
        assertEquals("#E57373", t.darkColors.error)
    }

    @Test
    fun testParseStrictChangelog_validEntry_returnsFullyDeserializedChangelog() {
        val json = """
            [
              {
                "changeId": "chg_001",
                "festivalId": "rhz-2027",
                "dataVersion": 2,
                "timestamp": "2026-12-07T12:00:00Z",
                "type": "NEW_BAND",
                "bandId": "band_heavysaurus",
                "newValue": "Heavysaurus",
                "source": {
                  "sourceId": "src_chg_01",
                  "sourceName": "Changelog Feed",
                  "url": "https://example.com/changelog"
                }
              }
            ]
        """.trimIndent()

        val entries = JsonDataParserValidator.parseStrictChangeLog(json)
        assertEquals(1, entries.size)
        val c = entries[0]
        assertEquals("chg_001", c.changeId)
        assertEquals("rhz-2027", c.festivalId)
        assertEquals(2, c.dataVersion)
        assertEquals("2026-12-07T12:00:00Z", c.timestamp)
        assertEquals(ChangeType.NEW_BAND, c.type)
        assertEquals("band_heavysaurus", c.bandId)
        assertEquals("Heavysaurus", c.newValue)
        assertNotNull(c.source)
        assertEquals("src_chg_01", c.source?.sourceId)
        assertEquals("Changelog Feed", c.source?.sourceName)
    }

    // --- NEGATIVE & SECURITY TESTS (STRICT IMPORT PATH) ---

    @Test(expected = IllegalArgumentException::class)
    fun testParseStrictManifest_missingChecksum_throwsException() {
        val json = """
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

        JsonDataParserValidator.parseStrictManifest(json)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testParseStrictManifest_unknownSchemaVersion999_throwsException() {
        val json = """
            {
              "schemaVersion": 999,
              "latestYear": 2026,
              "years": []
            }
        """.trimIndent()

        JsonDataParserValidator.parseStrictManifest(json)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testParseStrict_integerOverflowAboveMaxInt_throwsException() {
        val json = """
            {
              "schemaVersion": 1,
              "latestYear": 2147483648,
              "years": []
            }
        """.trimIndent()

        JsonDataParserValidator.parseStrictManifest(json)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testParseStrict_floatingPointForInteger_throwsException() {
        val json = """
            {
              "schemaVersion": 1.0,
              "latestYear": 2026,
              "years": []
            }
        """.trimIndent()

        JsonDataParserValidator.parseStrictManifest(json)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testParseStrict_veryLargeInteger_throwsException() {
        val json = """
            {
              "schemaVersion": 1,
              "latestYear": 99999999999999999999,
              "years": []
            }
        """.trimIndent()

        JsonDataParserValidator.parseStrictManifest(json)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testParseStrict_impossibleCalendarDate_throwsException() {
        val json = """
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

        JsonDataParserValidator.parseStrictFestivalYearData(json)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testParseStrict_duplicateJsonKeys_throwsException() {
        val json = """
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

        JsonDataParserValidator.parseStrictFestivalYearData(json)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testParseStrict_trailingDocument_throwsException() {
        val json = """
            {
              "schemaVersion": 1,
              "latestYear": 2026,
              "years": []
            }
            {
              "extra": "document"
            }
        """.trimIndent()

        JsonDataParserValidator.parseStrictManifest(json)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testParseBands_missingRequiredFields_throwsException() {
        val json = """
            [
              {
                "bandId": "band_heavysaurus"
              }
            ]
        """.trimIndent()
        JsonDataParserValidator.parseStrictBands(json)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testParseBands_wrongDataTypes_throwsException() {
        val json = """
            [
              {
                "bandId": 12345,
                "name": "Heavysaurus"
              }
            ]
        """.trimIndent()
        JsonDataParserValidator.parseStrictBands(json)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testParseFestivalYear_invalidEnum_throwsException() {
        val json = """
            {
              "festivalId": "rhz-2026",
              "year": 2026,
              "name": "ROCKHARZ 2026",
              "timeZone": "Europe/Berlin",
              "programStatus": "INVALID_ENUM_VALUE",
              "bandIds": [],
              "eventIds": [],
              "dataVersion": 1,
              "events": []
            }
        """.trimIndent()
        JsonDataParserValidator.parseStrictFestivalYearData(json)
    }

    @Test
    fun testParseSecurity_validOptionalNulls_succeeds() {
        val json = """
            [
              {
                "bandId": "band_heavysaurus",
                "name": "Heavysaurus",
                "country": null,
                "countryCode": null,
                "foundedYear": null,
                "genre": null,
                "description": null,
                "trivia": null,
                "spotifyUrl": null,
                "spotifyId": null,
                "musicBrainzId": null,
                "wikidataId": null,
                "logoUrl": null
              }
            ]
        """.trimIndent()
        val bands = JsonDataParserValidator.parseStrictBands(json)
        assertEquals(1, bands.size)
        assertEquals("band_heavysaurus", bands[0].bandId)
        assertNull(bands[0].country)
        assertNull(bands[0].foundedYear)
    }

    @Test
    fun testParseSecurity_missingOptionalFields_succeeds() {
        val json = """
            [
              {
                "bandId": "band_heavysaurus",
                "name": "Heavysaurus"
              }
            ]
        """.trimIndent()
        val bands = JsonDataParserValidator.parseStrictBands(json)
        assertEquals(1, bands.size)
        assertEquals("band_heavysaurus", bands[0].bandId)
        assertEquals("Heavysaurus", bands[0].name)
        assertTrue(bands[0].alternativeNames.isEmpty())
        assertTrue(bands[0].subgenres.isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun testSchemaLoading_httpExternalReference_throwsException() {
        val schemaJson = """
            {
              "${'$'}ref": "http://example.com/external_schema.json"
            }
        """.trimIndent()
        JsonSchemaValidator.loadSchemaFromJsonString(schemaJson)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testSchemaLoading_relativeExternalReference_throwsException() {
        val schemaJson = """
            {
              "${'$'}ref": "other_schema.json"
            }
        """.trimIndent()
        JsonSchemaValidator.loadSchemaFromJsonString(schemaJson)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testSchemaLoading_classpathReference_throwsException() {
        val schemaJson = """
            {
              "${'$'}ref": "classpath:schema/manifest.schema.json"
            }
        """.trimIndent()
        JsonSchemaValidator.loadSchemaFromJsonString(schemaJson)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testSchemaLoading_fileReference_throwsException() {
        val schemaJson = """
            {
              "${'$'}ref": "file:///etc/passwd"
            }
        """.trimIndent()
        JsonSchemaValidator.loadSchemaFromJsonString(schemaJson)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testSchemaLoading_jarReference_throwsException() {
        val schemaJson = """
            {
              "${'$'}ref": "jar:file:/app.jar!/schema.json"
            }
        """.trimIndent()
        JsonSchemaValidator.loadSchemaFromJsonString(schemaJson)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testSchemaLoading_invalidSchemaId_throwsException() {
        val schemaJson = """
            {
              "${'$'}id": "http://example.com/unallowed_schema",
              "type": "object"
            }
        """.trimIndent()
        JsonSchemaValidator.loadSchemaFromJsonString(schemaJson)
    }

    @Test
    fun testSchemaLoading_validInternalJsonPointer_succeeds() {
        val schemaJson = """
            {
              "${'$'}schema": "http://json-schema.org/draft-07/schema#",
              "type": "object",
              "properties": {
                "name": { "${'$'}ref": "#/definitions/NameType" }
              },
              "definitions": {
                "NameType": { "type": "string" }
              }
            }
        """.trimIndent()
        val schema = JsonSchemaValidator.loadSchemaFromJsonString(schemaJson)
        assertNotNull(schema)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testSchemaLoading_corruptedSchema_throwsException() {
        val schemaJson = """
            {
              "type": "object",
              "properties": {
        """.trimIndent()
        JsonSchemaValidator.loadSchemaFromJsonString(schemaJson)
    }

    @Test
    fun testParseStrict_malformedObjectInArray_rejectsEntireDocument() {
        val json = """
            [
              {
                "bandId": "band_heavysaurus",
                "name": "Heavysaurus",
                "images": [
                  {
                    "imageId": "img_001",
                    "url": "https://example.com/photo.jpg"
                  },
                  {
                    "imageId": "img_002",
                    "url": ""
                  }
                ]
              }
            ]
        """.trimIndent()

        try {
            JsonDataParserValidator.parseStrictBands(json)
            assertTrue("Malformed item in array must throw exception and reject entire document", false)
        } catch (e: IllegalArgumentException) {
            assertTrue("Exception message should contain path information: ${e.message}",
                e.message!!.contains("$.images[1]") || e.message!!.contains("Schema-Validierungsfehler")
            )
        }
    }

    @Test
    fun testParseStrict_structuredErrorContainsPath_verifiesJsonPath() {
        val json = """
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

        try {
            JsonDataParserValidator.parseStrictManifest(json)
            assertTrue("Invalid dataVersion 0 must cause exception", false)
        } catch (e: IllegalArgumentException) {
            assertTrue("Error message must report path $.years[0].dataVersion: ${e.message}",
                e.message!!.contains("$.years[0].dataVersion")
            )
        }
    }
}

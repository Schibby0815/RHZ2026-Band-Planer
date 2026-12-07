package com.rhz2026bandplaner.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime

object JsonDataParserValidator {

    fun parseManifest(jsonString: String): FestivalManifest {
        val root = JSONObject(jsonString)
        val schemaVer = root.optInt("schemaVersion", 1)
        val latestYear = root.optInt("latestYear", 2027)
        val yearsArray = root.getJSONArray("years")

        val years = mutableListOf<ManifestFestivalYear>()
        for (i in 0 until yearsArray.length()) {
            val obj = yearsArray.getJSONObject(i)
            years.add(
                ManifestFestivalYear(
                    festivalId = obj.getString("festivalId"),
                    year = obj.getInt("year"),
                    dataVersion = obj.getInt("dataVersion"),
                    dataUrl = obj.getString("dataUrl"),
                    checksumSha256 = if (obj.has("checksumSha256")) obj.getString("checksumSha256") else null,
                ),
            )
        }
        return FestivalManifest(schemaVersion = schemaVer, latestYear = latestYear, years = years)
    }

    fun parseBands(jsonString: String): List<Band> {
        val array = JSONArray(jsonString)
        val bands = mutableListOf<Band>()

        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            bands.add(
                Band(
                    bandId = obj.getString("bandId"),
                    name = obj.getString("name"),
                    country = obj.optString("country", null),
                    countryCode = obj.optString("countryCode", null),
                    foundedYear = if (obj.has("foundedYear")) obj.getInt("foundedYear") else null,
                    genre = obj.optString("genre", null),
                    description = obj.optString("description", null),
                    trivia = obj.optString("trivia", null),
                    spotifyUrl = obj.optString("spotifyUrl", null),
                    spotifyId = obj.optString("spotifyId", null),
                ),
            )
        }
        return bands
    }

    fun parseFestivalYearData(jsonString: String): Pair<FestivalYearData, List<FestivalEvent>> {
        val obj = JSONObject(jsonString)
        val festivalId = obj.getString("festivalId")
        val year = obj.getInt("year")
        val name = obj.getString("name")
        val startDate = obj.optString("startDate", null)
        val endDate = obj.optString("endDate", null)
        val timeZone = obj.optString("timeZone", "Europe/Berlin")
        val programStatus = ProgramStatus.valueOf(obj.optString("programStatus", "ANNOUNCED"))
        val dataVersion = obj.optInt("dataVersion", 1)

        val bandIdsArray = obj.optJSONArray("bandIds") ?: JSONArray()
        val bandIds = (0 until bandIdsArray.length()).map { bandIdsArray.getString(it) }

        val eventIdsArray = obj.optJSONArray("eventIds") ?: JSONArray()
        val eventIds = (0 until eventIdsArray.length()).map { eventIdsArray.getString(it) }

        val yearData = FestivalYearData(
            festivalId = festivalId,
            year = year,
            name = name,
            startDate = startDate,
            endDate = endDate,
            timeZone = timeZone,
            programStatus = programStatus,
            bandIds = bandIds,
            eventIds = eventIds,
            dataVersion = dataVersion,
        )

        val events = mutableListOf<FestivalEvent>()
        if (obj.has("events")) {
            val eventsArray = obj.getJSONArray("events")
            for (i in 0 until eventsArray.length()) {
                val eObj = eventsArray.getJSONObject(i)
                val startTimeStr = eObj.optString("startTime", null)
                val endTimeStr = eObj.optString("endTime", null)

                events.add(
                    FestivalEvent(
                        eventId = eObj.getString("eventId"),
                        bandId = eObj.getString("bandId"),
                        festivalId = eObj.getString("festivalId"),
                        type = EventType.valueOf(eObj.optString("type", "BAND")),
                        dayDate = eObj.optString("dayDate", null),
                        startTime = if (!startTimeStr.isNullOrEmpty() && startTimeStr != "null") LocalDateTime.parse(startTimeStr) else null,
                        endTime = if (!endTimeStr.isNullOrEmpty() && endTimeStr != "null") LocalDateTime.parse(endTimeStr) else null,
                        stage = eObj.optString("stage", null),
                        status = EventStatus.valueOf(eObj.optString("status", "SCHEDULED")),
                        replacedEventId = eObj.optString("replacedEventId", null),
                    ),
                )
            }
        }

        return Pair(yearData, events)
    }

    fun parseThemes(jsonString: String): List<ThemePreset> {
        val array = JSONArray(jsonString)
        val themes = mutableListOf<ThemePreset>()

        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val themeId = obj.getString("themeId")
            val name = obj.getString("name")
            val yearRef = if (obj.has("festivalYearRef")) obj.getInt("festivalYearRef") else null

            val lObj = obj.getJSONObject("lightColors")
            val light = ColorSet(
                background = lObj.getString("background"),
                surface = lObj.getString("surface"),
                primaryText = lObj.getString("primaryText"),
                secondaryText = lObj.getString("secondaryText"),
                accent = lObj.getString("accent"),
                warning = lObj.getString("warning"),
                error = lObj.getString("error"),
            )

            val dObj = obj.getJSONObject("darkColors")
            val dark = ColorSet(
                background = dObj.getString("background"),
                surface = dObj.getString("surface"),
                primaryText = dObj.getString("primaryText"),
                secondaryText = dObj.getString("secondaryText"),
                accent = dObj.getString("accent"),
                warning = dObj.getString("warning"),
                error = dObj.getString("error"),
            )

            themes.add(ThemePreset(themeId, name, yearRef, light, dark))
        }
        return themes
    }
}

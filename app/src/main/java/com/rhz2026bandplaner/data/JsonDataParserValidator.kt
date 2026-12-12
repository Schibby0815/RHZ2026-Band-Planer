package com.rhz2026bandplaner.data

import com.fasterxml.jackson.databind.JsonNode
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime

object JsonDataParserValidator {

    private fun parseStrictLicenseInfo(node: JsonNode?): LicenseInfo? {
        if (node == null || node.isNull) return null
        return LicenseInfo(
            licenseName = node.get("licenseName").asText(),
            spdxId = node.get("spdxId")?.takeIf { !it.isNull }?.asText(),
            url = node.get("url")?.takeIf { !it.isNull }?.asText(),
            attributionText = node.get("attributionText")?.takeIf { !it.isNull }?.asText(),
            modificationNotice = node.get("modificationNotice")?.takeIf { !it.isNull }?.asText(),
        )
    }

    private fun parseStrictMediaVerification(node: JsonNode?): MediaVerification? {
        if (node == null || node.isNull || !node.isObject) return null
        return MediaVerification(
            status = node.get("status").asText(),
            verifiedBandId = node.get("verifiedBandId").asText(),
            verifiedImageId = node.get("verifiedImageId").asText(),
            verifiedSha256 = node.get("verifiedSha256").asText(),
            verifiedAt = node.get("verifiedAt").asText(),
            approvalSha256 = node.get("approvalSha256").asText(),
            sourceUrl = node.get("sourceUrl")?.takeIf { !it.isNull }?.asText(),
            revokedAt = node.get("revokedAt")?.takeIf { !it.isNull }?.asText(),
            revocationReason = node.get("revocationReason")?.takeIf { !it.isNull }?.asText(),
        )
    }

    private fun parseStrictDataSourceRef(node: JsonNode?): DataSourceRef? {
        if (node == null || node.isNull) return null
        return DataSourceRef(
            sourceId = node.get("sourceId").asText(),
            sourceName = node.get("sourceName").asText(),
            url = node.get("url")?.takeIf { !it.isNull }?.asText(),
            fetchedAt = node.get("fetchedAt")?.takeIf { !it.isNull }?.asText(),
            license = parseStrictLicenseInfo(node.get("license"))
        )
    }

    fun parseStrictManifest(jsonString: String): FestivalManifest {
        val (schemaResult, jsonNode) = JsonSchemaValidator.validateAndGetNode(jsonString, SchemaType.MANIFEST)
        if (!schemaResult.isValid || jsonNode == null) {
            throw IllegalArgumentException("Schema-Validierungsfehler beim strikten Importieren des Manifests: ${schemaResult.errors.joinToString("; ") { "${it.path}: ${it.message}" }}")
        }

        val schemaVersion = jsonNode.get("schemaVersion").asInt()
        val latestYear = jsonNode.get("latestYear").asInt()
        val yearsNode = jsonNode.get("years")

        val years = mutableListOf<ManifestFestivalYear>()
        if (yearsNode != null && yearsNode.isArray) {
            yearsNode.forEach { yr ->
                years.add(
                    ManifestFestivalYear(
                        festivalId = yr.get("festivalId").asText(),
                        year = yr.get("year").asInt(),
                        dataVersion = yr.get("dataVersion").asInt(),
                        dataUrl = yr.get("dataUrl").asText(),
                        checksumSha256 = yr.get("checksumSha256")?.takeIf { !it.isNull }?.asText()
                    )
                )
            }
        }

        return FestivalManifest(schemaVersion = schemaVersion, latestYear = latestYear, years = years)
    }

    fun parseStrictBands(jsonString: String): List<Band> {
        val (schemaResult, jsonNode) = JsonSchemaValidator.validateAndGetNode(jsonString, SchemaType.BANDS)
        if (!schemaResult.isValid || jsonNode == null) {
            throw IllegalArgumentException("Schema-Validierungsfehler beim strikten Importieren der Künstlerstammdaten: ${schemaResult.errors.joinToString("; ") { "${it.path}: ${it.message}" }}")
        }

        val bands = mutableListOf<Band>()
        if (jsonNode.isArray) {
            jsonNode.forEach { bNode ->
                val altNames = mutableListOf<String>()
                bNode.get("alternativeNames")?.forEach { altNames.add(it.asText()) }

                val subgenresList = mutableListOf<String>()
                bNode.get("subgenres")?.forEach { subgenresList.add(it.asText()) }

                val imagesList = mutableListOf<BandImage>()
                bNode.get("images")?.forEach { imgNode ->
                    val imgTypeStr: String? = imgNode.get("imageType")?.takeIf { !it.isNull }?.asText()
                    val imgType = if (imgTypeStr != null) ImageType.valueOf(imgTypeStr) else ImageType.PHOTO
                    imagesList.add(
                        BandImage(
                            imageId = imgNode.get("imageId").asText(),
                            imageType = imgType,
                            url = imgNode.get("url").asText(),
                            caption = imgNode.get("caption")?.takeIf { !it.isNull }?.asText(),
                            author = imgNode.get("author")?.takeIf { !it.isNull }?.asText(),
                            sourceUrl = imgNode.get("sourceUrl")?.takeIf { !it.isNull }?.asText(),
                            checksum = imgNode.get("checksum")?.takeIf { !it.isNull }?.asText(),
                            license = parseStrictLicenseInfo(imgNode.get("license")),
                            isApproved = false, // MUST NOT be read from untrusted JSON
                            title = imgNode.get("title")?.takeIf { !it.isNull }?.asText(),
                            localAssetPath = imgNode.get("localAssetPath")?.takeIf { !it.isNull }?.asText(),
                            mimeType = imgNode.get("mimeType")?.takeIf { !it.isNull }?.asText(),
                            width = imgNode.get("width")?.takeIf { !it.isNull }?.asInt(),
                            height = imgNode.get("height")?.takeIf { !it.isNull }?.asInt(),
                            fileSizeBytes = imgNode.get("fileSizeBytes")?.takeIf { !it.isNull }?.asLong(),
                            focalBiasY = imgNode.get("focalBiasY")?.takeIf { !it.isNull }?.asDouble()?.toFloat(),
                            mediaVerification = parseStrictMediaVerification(imgNode.get("mediaVerification")),
                        )
                    )
                }

                val sourcesList = mutableListOf<DataSourceRef>()
                bNode.get("sources")?.forEach { srcNode ->
                    parseStrictDataSourceRef(srcNode)?.let { sourcesList.add(it) }
                }

                val verificationNode = bNode.get("spotifyVerification")?.takeIf { !it.isNull && it.isObject }
                val spotifyVerification = verificationNode?.let { vNode ->
                    SpotifyVerification(
                        status = vNode.get("status").asText(),
                        verifiedBandId = vNode.get("verifiedBandId").asText(),
                        verifiedSpotifyId = vNode.get("verifiedSpotifyId").asText(),
                        verifiedAt = vNode.get("verifiedAt").asText(),
                        approvalSha256 = vNode.get("approvalSha256").asText(),
                        sourceUrl = vNode.get("sourceUrl")?.takeIf { !it.isNull }?.asText(),
                    )
                }

                bands.add(
                    Band(
                        bandId = bNode.get("bandId").asText(),
                        name = bNode.get("name").asText(),
                        alternativeNames = altNames,
                        country = bNode.get("country")?.takeIf { !it.isNull }?.asText(),
                        countryCode = bNode.get("countryCode")?.takeIf { !it.isNull }?.asText(),
                        foundedYear = bNode.get("foundedYear")?.takeIf { !it.isNull }?.asInt(),
                        genre = bNode.get("genre")?.takeIf { !it.isNull }?.asText(),
                        subgenres = subgenresList,
                        description = bNode.get("description")?.takeIf { !it.isNull }?.asText(),
                        trivia = bNode.get("trivia")?.takeIf { !it.isNull }?.asText(),
                        spotifyUrl = bNode.get("spotifyUrl")?.takeIf { !it.isNull }?.asText(),
                        spotifyId = bNode.get("spotifyId")?.takeIf { !it.isNull }?.asText(),
                        spotifyVerification = spotifyVerification,
                        musicBrainzId = bNode.get("musicBrainzId")?.takeIf { !it.isNull }?.asText(),
                        wikidataId = bNode.get("wikidataId")?.takeIf { !it.isNull }?.asText(),
                        logoUrl = bNode.get("logoUrl")?.takeIf { !it.isNull }?.asText(),
                        images = imagesList,
                        sources = sourcesList
                    )
                )
            }
        }
        return bands
    }

    fun parseStrictFestivalYearData(jsonString: String): Pair<FestivalYearData, List<FestivalEvent>> {
        val (schemaResult, jsonNode) = JsonSchemaValidator.validateAndGetNode(jsonString, SchemaType.FESTIVAL_YEAR)
        if (!schemaResult.isValid || jsonNode == null) {
            throw IllegalArgumentException("Schema-Validierungsfehler beim strikten Importieren der Festivaljahresdaten: ${schemaResult.errors.joinToString("; ") { "${it.path}: ${it.message}" }}")
        }

        val festivalId = jsonNode.get("festivalId").asText()
        val year = jsonNode.get("year").asInt()
        val name = jsonNode.get("name").asText()
        val startDate = jsonNode.get("startDate")?.takeIf { !it.isNull }?.asText()
        val endDate = jsonNode.get("endDate")?.takeIf { !it.isNull }?.asText()
        val timeZone = jsonNode.get("timeZone")?.asText() ?: "Europe/Berlin"
        val programStatus = ProgramStatus.valueOf(jsonNode.get("programStatus").asText())
        val themePresetId = jsonNode.get("themePresetId")?.takeIf { !it.isNull }?.asText()
        val dataVersion = jsonNode.get("dataVersion").asInt()
        val publishedAt = jsonNode.get("publishedAt")?.takeIf { !it.isNull }?.asText()

        val bandIds = mutableListOf<String>()
        jsonNode.get("bandIds")?.forEach { bandIds.add(it.asText()) }

        val eventIds = mutableListOf<String>()
        jsonNode.get("eventIds")?.forEach { eventIds.add(it.asText()) }

        val yearSourcesList = mutableListOf<DataSourceRef>()
        jsonNode.get("sources")?.forEach { srcNode ->
            parseStrictDataSourceRef(srcNode)?.let { yearSourcesList.add(it) }
        }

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
            themePresetId = themePresetId,
            dataVersion = dataVersion,
            publishedAt = publishedAt,
            sources = yearSourcesList
        )

        val events = mutableListOf<FestivalEvent>()
        jsonNode.get("events")?.forEach { eNode ->
            val startTimeStr = eNode.get("startTime")?.takeIf { !it.isNull }?.asText()
            val endTimeStr = eNode.get("endTime")?.takeIf { !it.isNull }?.asText()

            val eventSourcesList = mutableListOf<DataSourceRef>()
            eNode.get("sources")?.forEach { srcNode ->
                parseStrictDataSourceRef(srcNode)?.let { eventSourcesList.add(it) }
            }

            events.add(
                FestivalEvent(
                    eventId = eNode.get("eventId").asText(),
                    bandId = eNode.get("bandId").asText(),
                    festivalId = eNode.get("festivalId").asText(),
                    type = EventType.valueOf(eNode.get("type").asText()),
                    dayDate = eNode.get("dayDate")?.takeIf { !it.isNull }?.asText(),
                    startTime = if (!startTimeStr.isNullOrEmpty() && startTimeStr != "null") LocalDateTime.parse(startTimeStr) else null,
                    endTime = if (!endTimeStr.isNullOrEmpty() && endTimeStr != "null") LocalDateTime.parse(endTimeStr) else null,
                    stage = eNode.get("stage")?.takeIf { !it.isNull }?.asText(),
                    status = EventStatus.valueOf(eNode.get("status").asText()),
                    replacedEventId = eNode.get("replacedEventId")?.takeIf { !it.isNull }?.asText(),
                    sources = eventSourcesList
                )
            )
        }

        return Pair(yearData, events)
    }

    fun parseStrictThemes(jsonString: String): List<ThemePreset> {
        val (schemaResult, jsonNode) = JsonSchemaValidator.validateAndGetNode(jsonString, SchemaType.THEMES)
        if (!schemaResult.isValid || jsonNode == null) {
            throw IllegalArgumentException("Schema-Validierungsfehler beim strikten Importieren der Theme-Presets: ${schemaResult.errors.joinToString("; ") { "${it.path}: ${it.message}" }}")
        }

        val themes = mutableListOf<ThemePreset>()
        if (jsonNode.isArray) {
            jsonNode.forEach { tNode ->
                val themeId = tNode.get("themeId").asText()
                val name = tNode.get("name").asText()
                val yearRef = tNode.get("festivalYearRef")?.takeIf { !it.isNull }?.asInt()

                val lObj = tNode.get("lightColors")
                val light = ColorSet(
                    background = lObj.get("background").asText(),
                    surface = lObj.get("surface").asText(),
                    primaryText = lObj.get("primaryText").asText(),
                    secondaryText = lObj.get("secondaryText").asText(),
                    accent = lObj.get("accent").asText(),
                    warning = lObj.get("warning").asText(),
                    error = lObj.get("error").asText()
                )

                val dObj = tNode.get("darkColors")
                val dark = ColorSet(
                    background = dObj.get("background").asText(),
                    surface = dObj.get("surface").asText(),
                    primaryText = dObj.get("primaryText").asText(),
                    secondaryText = dObj.get("secondaryText").asText(),
                    accent = dObj.get("accent").asText(),
                    warning = dObj.get("warning").asText(),
                    error = dObj.get("error").asText()
                )

                themes.add(ThemePreset(themeId, name, yearRef, light, dark))
            }
        }
        return themes
    }

    fun parseStrictChangeLog(jsonString: String): List<ChangeLogEntry> {
        val (schemaResult, jsonNode) = JsonSchemaValidator.validateAndGetNode(jsonString, SchemaType.CHANGELOG)
        if (!schemaResult.isValid || jsonNode == null) {
            throw IllegalArgumentException("Schema-Validierungsfehler beim strikten Importieren des Changelogs: ${schemaResult.errors.joinToString("; ") { "${it.path}: ${it.message}" }}")
        }

        val entries = mutableListOf<ChangeLogEntry>()
        if (jsonNode.isArray) {
            jsonNode.forEach { cNode ->
                entries.add(
                    ChangeLogEntry(
                        changeId = cNode.get("changeId").asText(),
                        festivalId = cNode.get("festivalId").asText(),
                        dataVersion = cNode.get("dataVersion").asInt(),
                        timestamp = cNode.get("timestamp").asText(),
                        type = ChangeType.valueOf(cNode.get("type").asText()),
                        bandId = cNode.get("bandId")?.takeIf { !it.isNull }?.asText(),
                        eventId = cNode.get("eventId")?.takeIf { !it.isNull }?.asText(),
                        oldValue = cNode.get("oldValue")?.takeIf { !it.isNull }?.asText(),
                        newValue = cNode.get("newValue")?.takeIf { !it.isNull }?.asText(),
                        source = parseStrictDataSourceRef(cNode.get("source"))
                    )
                )
            }
        }
        return entries
    }

    // --- DEPRECATED / LEGACY COMPATIBILITY PATH (FOR OLDER TESTS) ---

    @Deprecated("Altformat / Kompatibilitätspfad - nicht für zukünftige produktive Importe geeignet.")
    fun parseManifest(jsonString: String, strict: Boolean = false): FestivalManifest {
        if (strict) return parseStrictManifest(jsonString)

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
                    checksumSha256 = if (obj.has("checksumSha256") && !obj.isNull("checksumSha256")) obj.getString("checksumSha256") else null,
                ),
            )
        }
        return FestivalManifest(schemaVersion = schemaVer, latestYear = latestYear, years = years)
    }

    private fun parseLicenseInfo(obj: JSONObject?): LicenseInfo? {
        if (obj == null) return null
        val licenseName = obj.optString("licenseName", null) ?: return null
        return LicenseInfo(
            licenseName = licenseName,
            spdxId = obj.optString("spdxId", null),
            url = obj.optString("url", null),
            attributionText = obj.optString("attributionText", null),
            modificationNotice = if (obj.has("modificationNotice") && !obj.isNull("modificationNotice")) obj.optString("modificationNotice", null) else null,
        )
    }

    private fun parseDataSourceRef(obj: JSONObject?): DataSourceRef? {
        if (obj == null) return null
        val sourceId = obj.optString("sourceId", null) ?: return null
        val sourceName = obj.optString("sourceName", "Unbekannte Quelle")
        return DataSourceRef(
            sourceId = sourceId,
            sourceName = sourceName,
            url = obj.optString("url", null),
            fetchedAt = obj.optString("fetchedAt", null),
            license = if (obj.has("license") && !obj.isNull("license")) parseLicenseInfo(obj.optJSONObject("license")) else null
        )
    }

    @Deprecated("Altformat / Kompatibilitätspfad - nicht für zukünftige produktive Importe geeignet.")
    fun parseBands(jsonString: String, strict: Boolean = false): List<Band> {
        if (strict) return parseStrictBands(jsonString)

        val array = JSONArray(jsonString)
        val bands = mutableListOf<Band>()

        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)

            val altNames = mutableListOf<String>()
            if (obj.has("alternativeNames")) {
                val altArr = obj.getJSONArray("alternativeNames")
                for (j in 0 until altArr.length()) {
                    altNames.add(altArr.getString(j))
                }
            }

            val subgenresList = mutableListOf<String>()
            if (obj.has("subgenres")) {
                val subArr = obj.getJSONArray("subgenres")
                for (j in 0 until subArr.length()) {
                    subgenresList.add(subArr.getString(j))
                }
            }

            val imagesList = mutableListOf<BandImage>()
            if (obj.has("images")) {
                val imgArr = obj.getJSONArray("images")
                for (j in 0 until imgArr.length()) {
                    val imgObj = imgArr.getJSONObject(j)
                    val imgTypeStr = imgObj.optString("imageType", "PHOTO")
                    val imgType = try { ImageType.valueOf(imgTypeStr) } catch (_: Exception) { ImageType.PHOTO }
                    imagesList.add(
                        BandImage(
                            imageId = imgObj.optString("imageId", "img_$j"),
                            imageType = imgType,
                            url = imgObj.getString("url"),
                            caption = imgObj.optString("caption", null),
                            author = imgObj.optString("author", null),
                            sourceUrl = imgObj.optString("sourceUrl", null),
                            license = if (imgObj.has("license") && !imgObj.isNull("license")) parseLicenseInfo(imgObj.optJSONObject("license")) else null,
                            checksum = imgObj.optString("checksum", null),
                            isApproved = false // MUST NOT be read from untrusted JSON
                        )
                    )
                }
            }

            val sourcesList = mutableListOf<DataSourceRef>()
            if (obj.has("sources")) {
                val srcArr = obj.getJSONArray("sources")
                for (j in 0 until srcArr.length()) {
                    val srcObj = srcArr.getJSONObject(j)
                    parseDataSourceRef(srcObj)?.let { sourcesList.add(it) }
                }
            }

            val spotifyVerification = if (obj.has("spotifyVerification") && !obj.isNull("spotifyVerification")) {
                val vObj = obj.optJSONObject("spotifyVerification")
                if (vObj != null) {
                    SpotifyVerification(
                        status = vObj.optString("status", ""),
                        verifiedBandId = vObj.optString("verifiedBandId", ""),
                        verifiedSpotifyId = vObj.optString("verifiedSpotifyId", ""),
                        verifiedAt = vObj.optString("verifiedAt", ""),
                        approvalSha256 = vObj.optString("approvalSha256", ""),
                        sourceUrl = if (vObj.has("sourceUrl") && !vObj.isNull("sourceUrl")) vObj.optString("sourceUrl", null) else null,
                    )
                } else {
                    null
                }
            } else {
                null
            }

            bands.add(
                Band(
                    bandId = obj.getString("bandId"),
                    name = obj.getString("name"),
                    alternativeNames = altNames,
                    country = obj.optString("country", null),
                    countryCode = obj.optString("countryCode", null),
                    foundedYear = if (obj.has("foundedYear") && !obj.isNull("foundedYear")) obj.getInt("foundedYear") else null,
                    genre = obj.optString("genre", null),
                    subgenres = subgenresList,
                    description = obj.optString("description", null),
                    trivia = obj.optString("trivia", null),
                    spotifyUrl = obj.optString("spotifyUrl", null),
                    spotifyId = obj.optString("spotifyId", null),
                    spotifyVerification = spotifyVerification,
                    musicBrainzId = obj.optString("musicBrainzId", null),
                    wikidataId = obj.optString("wikidataId", null),
                    logoUrl = obj.optString("logoUrl", null),
                    images = imagesList,
                    sources = sourcesList
                ),
            )
        }
        return bands
    }

    @Deprecated("Altformat / Kompatibilitätspfad - nicht für zukünftige produktive Importe geeignet.")
    fun parseFestivalYearData(jsonString: String, strict: Boolean = false): Pair<FestivalYearData, List<FestivalEvent>> {
        if (strict) return parseStrictFestivalYearData(jsonString)

        val obj = JSONObject(jsonString)
        val festivalId = obj.getString("festivalId")
        val year = obj.getInt("year")
        val name = obj.getString("name")
        val startDate = obj.optString("startDate", null)
        val endDate = obj.optString("endDate", null)
        val timeZone = obj.optString("timeZone", "Europe/Berlin")
        val programStatus = ProgramStatus.valueOf(obj.optString("programStatus", "ANNOUNCED"))
        val dataVersion = obj.optInt("dataVersion", 1)
        val publishedAt = obj.optString("publishedAt", null)

        val bandIdsArray = obj.optJSONArray("bandIds") ?: JSONArray()
        val bandIds = (0 until bandIdsArray.length()).map { bandIdsArray.getString(it) }

        val eventIdsArray = obj.optJSONArray("eventIds") ?: JSONArray()
        val eventIds = (0 until eventIdsArray.length()).map { eventIdsArray.getString(it) }

        val yearSourcesList = mutableListOf<DataSourceRef>()
        if (obj.has("sources")) {
            val srcArr = obj.getJSONArray("sources")
            for (j in 0 until srcArr.length()) {
                val srcObj = srcArr.getJSONObject(j)
                parseDataSourceRef(srcObj)?.let { yearSourcesList.add(it) }
            }
        }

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
            themePresetId = null,
            dataVersion = dataVersion,
            publishedAt = publishedAt,
            sources = yearSourcesList
        )

        val events = mutableListOf<FestivalEvent>()
        if (obj.has("events")) {
            val eventsArray = obj.getJSONArray("events")
            for (i in 0 until eventsArray.length()) {
                val eObj = eventsArray.getJSONObject(i)
                val startTimeStr = eObj.optString("startTime", null)
                val endTimeStr = eObj.optString("endTime", null)

                val eventSourcesList = mutableListOf<DataSourceRef>()
                if (eObj.has("sources")) {
                    val srcArr = eObj.getJSONArray("sources")
                    for (j in 0 until srcArr.length()) {
                        val srcObj = srcArr.getJSONObject(j)
                        parseDataSourceRef(srcObj)?.let { eventSourcesList.add(it) }
                    }
                }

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
                        sources = eventSourcesList
                    ),
                )
            }
        }

        return Pair(yearData, events)
    }

    @Deprecated("Altformat / Kompatibilitätspfad - nicht für zukünftige produktive Importe geeignet.")
    fun parseThemes(jsonString: String, strict: Boolean = false): List<ThemePreset> {
        if (strict) return parseStrictThemes(jsonString)

        val array = JSONArray(jsonString)
        val themes = mutableListOf<ThemePreset>()

        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val themeId = obj.getString("themeId")
            val name = obj.getString("name")
            val yearRef = if (obj.has("festivalYearRef") && !obj.isNull("festivalYearRef")) obj.getInt("festivalYearRef") else null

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

    @Deprecated("Altformat / Kompatibilitätspfad - nicht für zukünftige produktive Importe geeignet.")
    fun parseChangeLog(jsonString: String, strict: Boolean = false): List<ChangeLogEntry> {
        if (strict) return parseStrictChangeLog(jsonString)

        val array = JSONArray(jsonString)
        val entries = mutableListOf<ChangeLogEntry>()

        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val sourceObj = if (obj.has("source") && !obj.isNull("source")) obj.optJSONObject("source") else null

            entries.add(
                ChangeLogEntry(
                    changeId = obj.getString("changeId"),
                    festivalId = obj.getString("festivalId"),
                    dataVersion = obj.getInt("dataVersion"),
                    timestamp = obj.getString("timestamp"),
                    type = ChangeType.valueOf(obj.getString("type")),
                    bandId = obj.optString("bandId", null),
                    eventId = obj.optString("eventId", null),
                    oldValue = obj.optString("oldValue", null),
                    newValue = obj.optString("newValue", null),
                    source = parseDataSourceRef(sourceObj)
                )
            )
        }
        return entries
    }
}

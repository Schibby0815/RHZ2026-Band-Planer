package com.rhz2026bandplaner.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class RegisteredBandIdentity(
    val bandId: String,
    val canonicalName: String,
    val countryCode: String? = null,
    val internalSourceKey: String? = null,
    val musicBrainzId: String? = null,
    val spotifyId: String? = null,
    val wikidataId: String? = null,
    val knownAliases: List<String> = emptyList(),
    val requiresManualReview: Boolean = false,
    val reviewReason: String? = null,
)

data class RegisteredEventIdentity(
    val eventId: String,
    val festivalId: String,
    val bandId: String,
    val type: EventType,
    val slotIndex: Int = 1,
)

/**
 * Zentrales, versionierbares Band- und Event-ID-Register ohne Android-Abhängigkeiten.
 * Erfüllt strengste Kollisionserkennung, Unterstützung für interne/externe Quellidentitäten,
 * Konfliktprüfung und vollständige Serialisierbarkeit.
 */
class CentralIdRegistry(
    private val version: Int = 1,
    initialBands: List<RegisteredBandIdentity> = emptyList(),
    initialEvents: List<RegisteredEventIdentity> = emptyList(),
) {
    private val bandsMap = mutableMapOf<String, RegisteredBandIdentity>()
    private val eventsMap = mutableMapOf<String, RegisteredEventIdentity>()

    init {
        require(version == 1) { "Nicht unterstützte Registerversion: $version" }
        val validatorIssues = detectCorruptedState(initialBands, initialEvents)
        if (validatorIssues.isNotEmpty()) {
            throw IllegalArgumentException("Beschädigtes Register beim Initialisieren: ${validatorIssues.joinToString("; ")}")
        }
        for (b in initialBands) {
            bandsMap[b.bandId] = b
        }
        for (e in initialEvents) {
            eventsMap[e.eventId] = e
        }
    }

    @Synchronized
    fun getOrRegisterBand(
        name: String,
        countryCode: String? = null,
        internalSourceKey: String? = null,
        musicBrainzId: String? = null,
        spotifyId: String? = null,
        wikidataId: String? = null,
        disambiguation: String? = null,
    ): RegisteredBandIdentity {
        val cleanName = name.trim()
        val cleanCountry = countryCode?.trim()?.uppercase()

        val hasAnyId = !internalSourceKey.isNullOrBlank() || !musicBrainzId.isNullOrBlank() ||
            !spotifyId.isNullOrBlank() || !wikidataId.isNullOrBlank()

        if (!hasAnyId) {
            return RegisteredBandIdentity(
                bandId = "conflict_" + StableIdGenerator.generateBandId(cleanName, disambiguation),
                canonicalName = cleanName,
                countryCode = cleanCountry,
                requiresManualReview = true,
                reviewReason = "Band ohne verifizierte externe ID oder interne Identität angelegt."
            )
        }

        // 1. Suche nach verifizierten externen & internen IDs
        val idMatches = bandsMap.values.filter { band ->
            (!musicBrainzId.isNullOrBlank() && band.musicBrainzId == musicBrainzId) ||
                (!spotifyId.isNullOrBlank() && band.spotifyId == spotifyId) ||
                (!wikidataId.isNullOrBlank() && band.wikidataId == wikidataId) ||
                (!internalSourceKey.isNullOrBlank() && band.internalSourceKey == internalSourceKey)
        }.distinctBy { it.bandId }

        // Widersprüchliche Identitäten prüfen (Test A, B, M)
        if (idMatches.size > 1) {
            return RegisteredBandIdentity(
                bandId = "conflict_" + StableIdGenerator.generateBandId(cleanName, disambiguation),
                canonicalName = cleanName,
                countryCode = cleanCountry,
                internalSourceKey = internalSourceKey,
                musicBrainzId = musicBrainzId,
                spotifyId = spotifyId,
                wikidataId = wikidataId,
                knownAliases = listOf(cleanName),
                requiresManualReview = true,
                reviewReason = "Widersprüchliche externe/interne Identitäten erkannt (gleicher Datensatz matcht unterschiedliche Bestandskunden)",
            )
        }

        if (idMatches.size == 1) {
            val match = idMatches.first()

            val contradictsMb = !musicBrainzId.isNullOrBlank() && !match.musicBrainzId.isNullOrBlank() && match.musicBrainzId != musicBrainzId
            val contradictsSp = !spotifyId.isNullOrBlank() && !match.spotifyId.isNullOrBlank() && match.spotifyId != spotifyId
            val contradictsWd = !wikidataId.isNullOrBlank() && !match.wikidataId.isNullOrBlank() && match.wikidataId != wikidataId
            val contradictsInt = !internalSourceKey.isNullOrBlank() && !match.internalSourceKey.isNullOrBlank() && match.internalSourceKey != internalSourceKey

            if (contradictsMb || contradictsSp || contradictsWd || contradictsInt) {
                return RegisteredBandIdentity(
                    bandId = "conflict_" + StableIdGenerator.generateBandId(cleanName, disambiguation),
                    canonicalName = cleanName,
                    countryCode = cleanCountry,
                    internalSourceKey = internalSourceKey,
                    musicBrainzId = musicBrainzId,
                    spotifyId = spotifyId,
                    wikidataId = wikidataId,
                    knownAliases = listOf(cleanName),
                    requiresManualReview = true,
                    reviewReason = "Widersprüchliche Identitäten innerhalb eines bekannten Datensatzes.",
                )
            }

            val newAliases = if (!match.knownAliases.contains(cleanName) && !match.canonicalName.equals(cleanName, ignoreCase = true)) {
                match.knownAliases + cleanName
            } else {
                match.knownAliases
            }

            val updated = match.copy(
                knownAliases = newAliases,
                musicBrainzId = match.musicBrainzId ?: musicBrainzId,
                spotifyId = match.spotifyId ?: spotifyId,
                wikidataId = match.wikidataId ?: wikidataId,
                internalSourceKey = match.internalSourceKey ?: internalSourceKey,
                countryCode = match.countryCode ?: cleanCountry,
            )
            bandsMap[updated.bandId] = updated
            return updated
        }

        // 2. Namens- / Alias-Suche
        val nameMatches = bandsMap.values.filter { band ->
            band.canonicalName.equals(cleanName, ignoreCase = true) ||
                band.knownAliases.any { alias -> alias.equals(cleanName, ignoreCase = true) }
        }

        val conflictingNameMatches = nameMatches.filter { match ->
            val hasDifferentIntKey = !internalSourceKey.isNullOrBlank() && !match.internalSourceKey.isNullOrBlank() && internalSourceKey != match.internalSourceKey
            !hasDifferentIntKey
        }

        if (conflictingNameMatches.isNotEmpty()) {
            return RegisteredBandIdentity(
                bandId = "conflict_" + StableIdGenerator.generateBandId(cleanName, disambiguation),
                canonicalName = cleanName,
                countryCode = cleanCountry,
                internalSourceKey = internalSourceKey,
                musicBrainzId = musicBrainzId,
                spotifyId = spotifyId,
                wikidataId = wikidataId,
                knownAliases = listOf(cleanName),
                requiresManualReview = true,
                reviewReason = "Gleichnamiger Name gefunden, aber keine eindeutige Identitätszuordnung möglich.",
            )
        }

        // 3. Neue ID vergeben mit absolut kollisionsfreier Inkrementierung
        val baseSlug = StableIdGenerator.generateBandId(cleanName, disambiguation)
        var candidateId = baseSlug
        var counter = 1

        while (bandsMap.containsKey(candidateId)) {
            counter++
            candidateId = "${baseSlug}_$counter"
        }

        val newBand = RegisteredBandIdentity(
            bandId = candidateId,
            canonicalName = cleanName,
            countryCode = cleanCountry,
            internalSourceKey = internalSourceKey,
            musicBrainzId = musicBrainzId,
            spotifyId = spotifyId,
            wikidataId = wikidataId,
            knownAliases = listOf(cleanName),
            requiresManualReview = false,
        )

        bandsMap[candidateId] = newBand
        return newBand
    }

    @Synchronized
    fun getOrRegisterEvent(
        festivalId: String,
        bandId: String,
        type: EventType,
        slotIndex: Int = 1,
    ): RegisteredEventIdentity {
        require(festivalId.isNotBlank()) { "Leere Festival-ID muss abgelehnt werden." }
        require(bandsMap.containsKey(bandId)) { "Unbekannte Band-ID muss abgelehnt werden" }
        require(slotIndex >= 1) { "Negativer Slot-Index oder Slot-Index 0 muss abgelehnt werden." }

        val existing = eventsMap.values.find {
            it.festivalId.equals(festivalId, ignoreCase = true) &&
                it.bandId == bandId &&
                it.type == type &&
                it.slotIndex == slotIndex
        }

        if (existing != null) {
            return existing
        }

        val generatedEventId = StableIdGenerator.generateEventId(festivalId, bandId, type, slotIndex)
        var candidateEventId = generatedEventId
        var counter = 1

        while (eventsMap.containsKey(candidateEventId)) {
            counter++
            candidateEventId = "${generatedEventId}_$counter"
        }

        val newEvent = RegisteredEventIdentity(
            eventId = candidateEventId,
            festivalId = festivalId,
            bandId = bandId,
            type = type,
            slotIndex = slotIndex,
        )
        eventsMap[candidateEventId] = newEvent
        return newEvent
    }

    fun getAllBands(): List<RegisteredBandIdentity> = bandsMap.values.toList()
    fun getAllEvents(): List<RegisteredEventIdentity> = eventsMap.values.toList()
    fun getVersion(): Int = version

    fun saveToFile(file: File) {
        file.writeText(toJsonString(), Charsets.UTF_8)
    }

    fun toJsonString(): String {
        val root = JSONObject()
        root.put("version", version)

        val bandsArray = JSONArray()
        for (b in bandsMap.values) {
            val bObj = JSONObject()
            bObj.put("bandId", b.bandId)
            bObj.put("canonicalName", b.canonicalName)
            if (b.countryCode != null) bObj.put("countryCode", b.countryCode)
            if (b.internalSourceKey != null) bObj.put("internalSourceKey", b.internalSourceKey)
            if (b.musicBrainzId != null) bObj.put("musicBrainzId", b.musicBrainzId)
            if (b.spotifyId != null) bObj.put("spotifyId", b.spotifyId)
            if (b.wikidataId != null) bObj.put("wikidataId", b.wikidataId)

            val aliasesArray = JSONArray()
            b.knownAliases.forEach { aliasesArray.put(it) }
            bObj.put("knownAliases", aliasesArray)

            bObj.put("requiresManualReview", b.requiresManualReview)
            if (b.reviewReason != null) bObj.put("reviewReason", b.reviewReason)

            bandsArray.put(bObj)
        }
        root.put("bands", bandsArray)

        val eventsArray = JSONArray()
        for (e in eventsMap.values) {
            val eObj = JSONObject()
            eObj.put("eventId", e.eventId)
            eObj.put("festivalId", e.festivalId)
            eObj.put("bandId", e.bandId)
            eObj.put("type", e.type.name)
            eObj.put("slotIndex", e.slotIndex)
            eventsArray.put(eObj)
        }
        root.put("events", eventsArray)

        return root.toString(2)
    }

    companion object {
        fun detectCorruptedState(bands: List<RegisteredBandIdentity>, events: List<RegisteredEventIdentity>): List<String> {
            val issues = mutableListOf<String>()
            val bandIdsSeen = mutableSetOf<String>()
            val eventIdsSeen = mutableSetOf<String>()
            val mbIdsSeen = mutableSetOf<String>()
            val spIdsSeen = mutableSetOf<String>()
            val wdIdsSeen = mutableSetOf<String>()
            val intKeysSeen = mutableSetOf<String>()
            val logicalEventsSeen = mutableSetOf<String>()
            val validBandIds = bands.map { it.bandId }.toSet()

            for (b in bands) {
                if (b.bandId.isBlank()) issues.add("Band mit leerer ID gefunden.")
                if (bandIdsSeen.contains(b.bandId)) issues.add("Doppelte Band-ID '${b.bandId}' im Register.")
                bandIdsSeen.add(b.bandId)

                if (!b.musicBrainzId.isNullOrBlank()) {
                    if (mbIdsSeen.contains(b.musicBrainzId)) issues.add("Doppelte MusicBrainz-ID '${b.musicBrainzId}' bei mehreren Bands.")
                    mbIdsSeen.add(b.musicBrainzId)
                }
                if (!b.spotifyId.isNullOrBlank()) {
                    if (spIdsSeen.contains(b.spotifyId)) issues.add("Doppelte Spotify-ID '${b.spotifyId}' bei mehreren Bands.")
                    spIdsSeen.add(b.spotifyId)
                }
                if (!b.wikidataId.isNullOrBlank()) {
                    if (wdIdsSeen.contains(b.wikidataId)) issues.add("Doppelte Wikidata-ID '${b.wikidataId}' bei mehreren Bands.")
                    wdIdsSeen.add(b.wikidataId)
                }
                if (!b.internalSourceKey.isNullOrBlank()) {
                    if (intKeysSeen.contains(b.internalSourceKey)) issues.add("Doppelter interner Schlüssel '${b.internalSourceKey}' bei mehreren Bands.")
                    intKeysSeen.add(b.internalSourceKey)
                }
            }

            for (e in events) {
                if (e.eventId.isBlank()) issues.add("Event mit leerer ID gefunden.")
                if (eventIdsSeen.contains(e.eventId)) issues.add("Doppelte Event-ID '${e.eventId}' im Register.")
                eventIdsSeen.add(e.eventId)

                val logicalKey = "${e.festivalId.lowercase()}_${e.bandId}_${e.type.name}_${e.slotIndex}"
                if (logicalEventsSeen.contains(logicalKey)) {
                    issues.add("Doppelte logische Event-Identität ($logicalKey) im Register.")
                }
                logicalEventsSeen.add(logicalKey)

                if (!validBandIds.contains(e.bandId)) {
                    issues.add("Event '${e.eventId}' referenziert nicht existierende Band-ID '${e.bandId}'.")
                }
                if (e.festivalId.isBlank()) {
                    issues.add("Event '${e.eventId}' hat leere Festival-ID.")
                }
                if (e.slotIndex < 1) {
                    issues.add("Event '${e.eventId}' hat ungültigen Slot-Index < 1.")
                }
            }

            return issues
        }

        fun loadFromFile(file: File): CentralIdRegistry {
            return fromJsonString(file.readText(Charsets.UTF_8))
        }

        fun fromJsonString(jsonString: String): CentralIdRegistry {
            val root = JSONObject(jsonString)
            val verObj = root.get("version") // Throws JSONException if missing
            if (verObj !is Int) {
                throw IllegalArgumentException("Nicht ganzzahlige Version muss abgelehnt werden.")
            }
            val ver = verObj
            if (ver != 1) {
                throw IllegalArgumentException("Nicht unterstützte Registerversion: $ver")
            }

            val bandsList = mutableListOf<RegisteredBandIdentity>()
            val bandsArray = root.getJSONArray("bands")
            for (i in 0 until bandsArray.length()) {
                val obj = bandsArray.getJSONObject(i)
                bandsList.add(
                    RegisteredBandIdentity(
                        bandId = obj.getString("bandId"),
                        canonicalName = obj.getString("canonicalName"),
                        countryCode = if (obj.has("countryCode")) obj.getString("countryCode") else null,
                        internalSourceKey = if (obj.has("internalSourceKey")) obj.getString("internalSourceKey") else null,
                        musicBrainzId = if (obj.has("musicBrainzId")) obj.getString("musicBrainzId") else null,
                        spotifyId = if (obj.has("spotifyId")) obj.getString("spotifyId") else null,
                        wikidataId = if (obj.has("wikidataId")) obj.getString("wikidataId") else null,
                        knownAliases = (0 until (obj.optJSONArray("knownAliases")?.length() ?: 0)).map { obj.getJSONArray("knownAliases").getString(it) },
                        requiresManualReview = obj.optBoolean("requiresManualReview", false),
                        reviewReason = if (obj.has("reviewReason")) obj.getString("reviewReason") else null,
                    ),
                )
            }

            val eventsList = mutableListOf<RegisteredEventIdentity>()
            val eventsArray = root.getJSONArray("events")
            for (i in 0 until eventsArray.length()) {
                val obj = eventsArray.getJSONObject(i)
                eventsList.add(
                    RegisteredEventIdentity(
                        eventId = obj.getString("eventId"),
                        festivalId = obj.getString("festivalId"),
                        bandId = obj.getString("bandId"),
                        type = EventType.valueOf(obj.getString("type")),
                        slotIndex = obj.optInt("slotIndex", 1),
                    ),
                )
            }

            val issues = detectCorruptedState(bandsList, eventsList)
            if (issues.isNotEmpty()) {
                throw IllegalArgumentException("Beschädigtes Register beim Laden: ${issues.joinToString("; ")}")
            }

            return CentralIdRegistry(version = ver, initialBands = bandsList, initialEvents = eventsList)
        }
    }
}

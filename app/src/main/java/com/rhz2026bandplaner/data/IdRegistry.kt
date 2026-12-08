package com.rhz2026bandplaner.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class RegisteredBandIdentity(
    val bandId: String,
    val canonicalName: String,
    val countryCode: String? = null,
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
 * Reines Kotlin ID-Register ohne Android-Kontext oder SharedPreferences.
 * Dient der zentralen Vergabe, Persistierung und Deserialisierung von Band- und Event-IDs.
 */
class CentralIdRegistry(
    private var version: Int = 1,
    initialBands: List<RegisteredBandIdentity> = emptyList(),
    initialEvents: List<RegisteredEventIdentity> = emptyList(),
) {
    private val bandsMap = mutableMapOf<String, RegisteredBandIdentity>()
    private val eventsMap = mutableMapOf<String, RegisteredEventIdentity>()

    init {
        for (b in initialBands) {
            if (bandsMap.containsKey(b.bandId)) {
                throw IllegalArgumentException("Doppelte Band-ID '${b.bandId}' im Register unzulässig.")
            }
            bandsMap[b.bandId] = b
        }
        for (e in initialEvents) {
            if (eventsMap.containsKey(e.eventId)) {
                throw IllegalArgumentException("Doppelte Event-ID '${e.eventId}' im Register unzulässig.")
            }
            eventsMap[e.eventId] = e
        }
    }

    @Synchronized
    fun getOrRegisterBand(
        name: String,
        countryCode: String? = null,
        musicBrainzId: String? = null,
        spotifyId: String? = null,
        wikidataId: String? = null,
        disambiguation: String? = null,
    ): RegisteredBandIdentity {
        val cleanName = name.trim()
        val cleanCountry = countryCode?.trim()?.uppercase()

        // 1. Suche nach verifizierter externer ID (MusicBrainz, Spotify, Wikidata)
        if (!musicBrainzId.isNullOrBlank()) {
            val match = bandsMap.values.find { it.musicBrainzId == musicBrainzId }
            if (match != null) {
                return updateAliasesAndReturn(match, cleanName)
            }
        }
        if (!spotifyId.isNullOrBlank()) {
            val match = bandsMap.values.find { it.spotifyId == spotifyId }
            if (match != null) {
                return updateAliasesAndReturn(match, cleanName)
            }
        }
        if (!wikidataId.isNullOrBlank()) {
            val match = bandsMap.values.find { it.wikidataId == wikidataId }
            if (match != null) {
                return updateAliasesAndReturn(match, cleanName)
            }
        }

        // 2. Namens- / Alias-Suche
        val nameMatches = bandsMap.values.filter { band ->
            band.canonicalName.equals(cleanName, ignoreCase = true) ||
                band.knownAliases.any { it.equals(cleanName, ignoreCase = true) }
        }

        val isDifferentExternalId = (!musicBrainzId.isNullOrBlank() && nameMatches.any { it.musicBrainzId != null && it.musicBrainzId != musicBrainzId }) ||
            (!spotifyId.isNullOrBlank() && nameMatches.any { it.spotifyId != null && it.spotifyId != spotifyId })

        // Nur bei eindeutiger, verifizierter externer ID automatisch matchen und zusammenführen
        if (nameMatches.size == 1 && !isDifferentExternalId && (!musicBrainzId.isNullOrBlank() || !spotifyId.isNullOrBlank() || !wikidataId.isNullOrBlank())) {
            val match = nameMatches.first()
            if (countryCode == null || match.countryCode == null || match.countryCode.equals(countryCode, ignoreCase = true)) {
                return updateAliasesAndReturn(match, cleanName)
            }
        }

        // 3. Neue ID vergeben mit absolut kollisionsfreier Inkrementierung.
        // Falls Namensübereinstimmung OHNE verifizierte externe ID vorliegt -> Zur manuellen Prüfung markieren und als eigenständige Band anlegen!
        val baseSlug = StableIdGenerator.generateBandId(cleanName, disambiguation)
        var candidateId = baseSlug
        var counter = 1

        while (bandsMap.containsKey(candidateId)) {
            counter++
            candidateId = "${baseSlug}_$counter"
        }

        val requiresReview = nameMatches.isNotEmpty() || (musicBrainzId.isNullOrBlank() && spotifyId.isNullOrBlank() && wikidataId.isNullOrBlank())
        val reviewReason = if (nameMatches.isNotEmpty()) {
            "Gleichnamiger Name '$cleanName' gefunden; da keine verifizierte externe ID vorlag, als neue eigenständige Band mit Prüfbedarf angelegt."
        } else {
            "Band ohne verifizierte externe ID angelegt."
        }

        val newBand = RegisteredBandIdentity(
            bandId = candidateId,
            canonicalName = cleanName,
            countryCode = cleanCountry,
            musicBrainzId = musicBrainzId,
            spotifyId = spotifyId,
            wikidataId = wikidataId,
            knownAliases = listOf(cleanName),
            requiresManualReview = requiresReview,
            reviewReason = reviewReason,
        )

        bandsMap[candidateId] = newBand
        return newBand
    }

    private fun updateAliasesAndReturn(existing: RegisteredBandIdentity, newName: String): RegisteredBandIdentity {
        val updated = if (!existing.knownAliases.contains(newName) && !existing.canonicalName.equals(newName, ignoreCase = true)) {
            existing.copy(knownAliases = existing.knownAliases + newName)
        } else {
            existing
        }
        bandsMap[updated.bandId] = updated
        return updated
    }

    @Synchronized
    fun getOrRegisterEvent(
        festivalId: String,
        bandId: String,
        type: EventType,
        slotIndex: Int = 1,
    ): RegisteredEventIdentity {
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
        var counter = slotIndex

        while (eventsMap.containsKey(candidateEventId)) {
            counter++
            candidateEventId = StableIdGenerator.generateEventId(festivalId, bandId, type, counter)
        }

        val newEvent = RegisteredEventIdentity(
            eventId = candidateEventId,
            festivalId = festivalId,
            bandId = bandId,
            type = type,
            slotIndex = counter,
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
        fun loadFromFile(file: File): CentralIdRegistry {
            return fromJsonString(file.readText(Charsets.UTF_8))
        }

        fun fromJsonString(jsonString: String): CentralIdRegistry {
            val root = JSONObject(jsonString)
            val ver = root.optInt("version", 1)

            val bandsList = mutableListOf<RegisteredBandIdentity>()
            val bandIdsSeen = mutableSetOf<String>()

            val bandsArray = root.getJSONArray("bands")
            for (i in 0 until bandsArray.length()) {
                val obj = bandsArray.getJSONObject(i)
                val bandId = obj.getString("bandId")
                if (bandIdsSeen.contains(bandId)) {
                    throw IllegalArgumentException("Beschädigtes Register: Doppelte Band-ID '$bandId' in JSON gefunden.")
                }
                bandIdsSeen.add(bandId)

                val aliasesArray = obj.optJSONArray("knownAliases") ?: JSONArray()
                val aliases = (0 until aliasesArray.length()).map { aliasesArray.getString(it) }

                bandsList.add(
                    RegisteredBandIdentity(
                        bandId = bandId,
                        canonicalName = obj.getString("canonicalName"),
                        countryCode = if (obj.has("countryCode")) obj.getString("countryCode") else null,
                        musicBrainzId = if (obj.has("musicBrainzId")) obj.getString("musicBrainzId") else null,
                        spotifyId = if (obj.has("spotifyId")) obj.getString("spotifyId") else null,
                        wikidataId = if (obj.has("wikidataId")) obj.getString("wikidataId") else null,
                        knownAliases = aliases,
                        requiresManualReview = obj.optBoolean("requiresManualReview", false),
                        reviewReason = if (obj.has("reviewReason")) obj.getString("reviewReason") else null,
                    ),
                )
            }

            val eventsList = mutableListOf<RegisteredEventIdentity>()
            val eventIdsSeen = mutableSetOf<String>()

            val eventsArray = root.getJSONArray("events")
            for (i in 0 until eventsArray.length()) {
                val obj = eventsArray.getJSONObject(i)
                val eventId = obj.getString("eventId")
                if (eventIdsSeen.contains(eventId)) {
                    throw IllegalArgumentException("Beschädigtes Register: Doppelte Event-ID '$eventId' in JSON gefunden.")
                }
                eventIdsSeen.add(eventId)

                eventsList.add(
                    RegisteredEventIdentity(
                        eventId = eventId,
                        festivalId = obj.getString("festivalId"),
                        bandId = obj.getString("bandId"),
                        type = EventType.valueOf(obj.getString("type")),
                        slotIndex = obj.optInt("slotIndex", 1),
                    ),
                )
            }

            return CentralIdRegistry(version = ver, initialBands = bandsList, initialEvents = eventsList)
        }
    }
}

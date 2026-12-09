package com.rhz2026bandplaner.data

import com.fasterxml.jackson.databind.JsonNode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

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
) {
    init {
        require(bandId.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) { "Ungültige Band-ID: $bandId" }
    }
}

data class RegisteredEventIdentity(
    val eventId: String,
    val festivalId: String,
    val bandId: String,
    val type: EventType,
    val slotIndex: Int = 1,
) {
    init {
        require(eventId.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) { "Ungültige Event-ID: $eventId" }
        require(festivalId.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) { "Ungültige Festival-ID: $festivalId" }
        require(bandId.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) { "Ungültige Band-ID: $bandId" }
    }
}

data class EventIdentityKey(
    val festivalId: String,
    val bandId: String,
    val type: EventType,
    val slotIndex: Int,
)

/**
 * Zentrales, versionierbares Band- und Event-ID-Register ohne Android-Abhängigkeiten.
 * Erfüllt strengste Kollisionserkennung, Unterstützung für interne/externe Quellidentitäten,
 * Konfliktprüfung und vollständige Serialisierbarkeit.
 *
 * Schutzgrenzen:
 * - Prozessgrenzen: Die pfadbasierte Sperre (PATH_LOCKS) synchronisiert Thread-Zugriffe innerhalb derselben JVM-Instanz.
 *   Für prozessübergreifenden Schutz mehrerer separater OS-Prozesse wären Betriebssystem-File-Locks (FileChannel.lock) nötig.
 * - Stromausfälle & Abstürze: Der atomare Austausch via AtomicMove und `fd.sync()` schützt die Dateiintegrität
 *   beim Ersetzen, schützt jedoch nicht vor dem Verlust ungespeicherter In-Memory-Änderungen vor dem Schreibvorgang.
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
            bandsMap[b.bandId] = b.copy(knownAliases = Collections.unmodifiableList(ArrayList(b.knownAliases)))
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
        val cleanCountry = countryCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val cleanInt = internalSourceKey?.trim()?.takeIf { it.isNotBlank() }
        val cleanMb = musicBrainzId?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        val cleanSp = spotifyId?.trim()?.takeIf { it.isNotBlank() }
        val cleanWd = wikidataId?.trim()?.uppercase()?.takeIf { it.isNotBlank() }

        val hasAnyId = cleanInt != null || cleanMb != null || cleanSp != null || cleanWd != null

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
            (cleanMb != null && band.musicBrainzId == cleanMb) ||
                (cleanSp != null && band.spotifyId == cleanSp) ||
                (cleanWd != null && band.wikidataId == cleanWd) ||
                (cleanInt != null && band.internalSourceKey == cleanInt)
        }.distinctBy { it.bandId }

        // Widersprüchliche Identitäten prüfen
        if (idMatches.size > 1) {
            return RegisteredBandIdentity(
                bandId = "conflict_" + StableIdGenerator.generateBandId(cleanName, disambiguation),
                canonicalName = cleanName,
                countryCode = cleanCountry,
                internalSourceKey = cleanInt,
                musicBrainzId = cleanMb,
                spotifyId = cleanSp,
                wikidataId = cleanWd,
                knownAliases = Collections.unmodifiableList(listOf(cleanName)),
                requiresManualReview = true,
                reviewReason = "Widersprüchliche externe/interne Identitäten erkannt (gleicher Datensatz matcht unterschiedliche Bestandskunden)",
            )
        }

        if (idMatches.size == 1) {
            val match = idMatches.first()

            val contradictsMb = cleanMb != null && !match.musicBrainzId.isNullOrBlank() && match.musicBrainzId != cleanMb
            val contradictsSp = cleanSp != null && !match.spotifyId.isNullOrBlank() && match.spotifyId != cleanSp
            val contradictsWd = cleanWd != null && !match.wikidataId.isNullOrBlank() && match.wikidataId != cleanWd
            val contradictsInt = cleanInt != null && !match.internalSourceKey.isNullOrBlank() && match.internalSourceKey != cleanInt

            if (contradictsMb || contradictsSp || contradictsWd || contradictsInt) {
                return RegisteredBandIdentity(
                    bandId = "conflict_" + StableIdGenerator.generateBandId(cleanName, disambiguation),
                    canonicalName = cleanName,
                    countryCode = cleanCountry,
                    internalSourceKey = cleanInt,
                    musicBrainzId = cleanMb,
                    spotifyId = cleanSp,
                    wikidataId = cleanWd,
                    knownAliases = Collections.unmodifiableList(listOf(cleanName)),
                    requiresManualReview = true,
                    reviewReason = "Widersprüchliche Identitäten innerhalb eines bekannten Datensatzes.",
                )
            }

            val newAliasesList = if (!match.knownAliases.contains(cleanName) && !match.canonicalName.equals(cleanName, ignoreCase = true)) {
                match.knownAliases + cleanName
            } else {
                match.knownAliases
            }

            val updated = match.copy(
                knownAliases = Collections.unmodifiableList(ArrayList(newAliasesList)),
                musicBrainzId = match.musicBrainzId ?: cleanMb,
                spotifyId = match.spotifyId ?: cleanSp,
                wikidataId = match.wikidataId ?: cleanWd,
                internalSourceKey = match.internalSourceKey ?: cleanInt,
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
            val hasDifferentIntKey = cleanInt != null && !match.internalSourceKey.isNullOrBlank() && cleanInt != match.internalSourceKey
            !hasDifferentIntKey
        }

        if (conflictingNameMatches.isNotEmpty()) {
            return RegisteredBandIdentity(
                bandId = "conflict_" + StableIdGenerator.generateBandId(cleanName, disambiguation),
                canonicalName = cleanName,
                countryCode = cleanCountry,
                internalSourceKey = cleanInt,
                musicBrainzId = cleanMb,
                spotifyId = cleanSp,
                wikidataId = cleanWd,
                knownAliases = Collections.unmodifiableList(listOf(cleanName)),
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
            internalSourceKey = cleanInt,
            musicBrainzId = cleanMb,
            spotifyId = cleanSp,
            wikidataId = cleanWd,
            knownAliases = Collections.unmodifiableList(listOf(cleanName)),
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

    fun getAllBands(): List<RegisteredBandIdentity> {
        return Collections.unmodifiableList(
            bandsMap.values.map {
                it.copy(knownAliases = Collections.unmodifiableList(ArrayList(it.knownAliases)))
            }
        )
    }

    fun getAllEvents(): List<RegisteredEventIdentity> {
        return Collections.unmodifiableList(eventsMap.values.toList())
    }

    fun getVersion(): Int = version

    @Synchronized
    fun saveToFile(file: File, isExplicitReinitialization: Boolean = false) {
        synchronized(getPathLock(file)) {
            val candidateBandsMap = bandsMap.toMutableMap()
            val candidateEventsMap = eventsMap.toMutableMap()

            if (file.exists() && file.isFile) {
                val fileText = try {
                    file.readText(Charsets.UTF_8)
                } catch (e: Exception) {
                    throw IOException("Bestehende Registry-Datei '${file.absolutePath}' konnte nicht gelesen werden: ${e.message}", e)
                }

                val isFileEmpty = file.length() == 0L || fileText.trim().isEmpty()

                if (isFileEmpty && !isExplicitReinitialization) {
                    throw IllegalStateException("Leere bestehende Registry-Datei '${file.absolutePath}' darf im normalen Speichermodus nicht als gültiger Ausgangsbestand verwendet werden.")
                }

                if (!isFileEmpty) {
                    val diskRegistry = try {
                        fromJsonString(fileText)
                    } catch (e: Exception) {
                        if (!isExplicitReinitialization) {
                            throw IllegalStateException("Beschädigte bestehende Registry-Datei '${file.absolutePath}' darf nicht automatisch überschrieben werden: ${e.message}", e)
                        } else {
                            null
                        }
                    }

                    if (diskRegistry != null && !isExplicitReinitialization) {
                        for (diskBand in diskRegistry.getAllBands()) {
                            val localBand = candidateBandsMap[diskBand.bandId]
                            if (localBand == null) {
                                candidateBandsMap[diskBand.bandId] = diskBand
                            } else {
                                val localMb = localBand.musicBrainzId?.takeIf { it.isNotBlank() }
                                val diskMb = diskBand.musicBrainzId?.takeIf { it.isNotBlank() }
                                val localSp = localBand.spotifyId?.takeIf { it.isNotBlank() }
                                val diskSp = diskBand.spotifyId?.takeIf { it.isNotBlank() }
                                val localWd = localBand.wikidataId?.takeIf { it.isNotBlank() }
                                val diskWd = diskBand.wikidataId?.takeIf { it.isNotBlank() }
                                val localInt = localBand.internalSourceKey?.takeIf { it.isNotBlank() }
                                val diskInt = diskBand.internalSourceKey?.takeIf { it.isNotBlank() }

                                if (localMb != null && diskMb != null && localMb != diskMb) {
                                    throw IllegalStateException("Widersprüchliche Registry-Identität für Band '${diskBand.bandId}': MusicBrainz-ID '$localMb' vs '$diskMb'")
                                }
                                if (localSp != null && diskSp != null && localSp != diskSp) {
                                    throw IllegalStateException("Widersprüchliche Registry-Identität für Band '${diskBand.bandId}': Spotify-ID '$localSp' vs '$diskSp'")
                                }
                                if (localWd != null && diskWd != null && localWd != diskWd) {
                                    throw IllegalStateException("Widersprüchliche Registry-Identität für Band '${diskBand.bandId}': Wikidata-ID '$localWd' vs '$diskWd'")
                                }
                                if (localInt != null && diskInt != null && localInt != diskInt) {
                                    throw IllegalStateException("Widersprüchliche Registry-Identität für Band '${diskBand.bandId}': interner Schlüssel '$localInt' vs '$diskInt'")
                                }

                                val mergedAliases = (localBand.knownAliases + diskBand.knownAliases + listOf(localBand.canonicalName, diskBand.canonicalName))
                                    .map { it.trim() }
                                    .filter { it.isNotBlank() }
                                    .distinct()

                                val mergedBand = RegisteredBandIdentity(
                                    bandId = localBand.bandId,
                                    canonicalName = localBand.canonicalName,
                                    countryCode = (localBand.countryCode?.takeIf { it.isNotBlank() } ?: diskBand.countryCode?.takeIf { it.isNotBlank() })?.uppercase(),
                                    internalSourceKey = localInt ?: diskInt,
                                    musicBrainzId = localMb ?: diskMb,
                                    spotifyId = localSp ?: diskSp,
                                    wikidataId = localWd ?: diskWd,
                                    knownAliases = Collections.unmodifiableList(mergedAliases),
                                    requiresManualReview = localBand.requiresManualReview || diskBand.requiresManualReview,
                                    reviewReason = localBand.reviewReason ?: diskBand.reviewReason
                                )
                                candidateBandsMap[diskBand.bandId] = mergedBand
                            }
                        }

                        for (diskEvent in diskRegistry.getAllEvents()) {
                            val localEvent = candidateEventsMap[diskEvent.eventId]
                            if (localEvent == null) {
                                candidateEventsMap[diskEvent.eventId] = diskEvent
                            } else {
                                if (localEvent.festivalId != diskEvent.festivalId ||
                                    localEvent.bandId != diskEvent.bandId ||
                                    localEvent.type != diskEvent.type ||
                                    localEvent.slotIndex != diskEvent.slotIndex
                                ) {
                                    throw IllegalStateException("Widersprüchliche Event-Identität auf dem Datenträger für Event '${diskEvent.eventId}'.")
                                }
                            }
                        }
                    }
                }
            }

            val candidateBandsList = candidateBandsMap.values.toList()
            val candidateEventsList = candidateEventsMap.values.toList()

            val validatorIssues = detectCorruptedState(candidateBandsList, candidateEventsList)
            if (validatorIssues.isNotEmpty()) {
                throw IllegalStateException("CentralIdRegistry ist beschädigt und kann nicht gespeichert werden: ${validatorIssues.joinToString("; ")}")
            }

            val candidateRegistry = CentralIdRegistry(version = version, initialBands = candidateBandsList, initialEvents = candidateEventsList)
            val jsonString = candidateRegistry.toJsonString()

            val (schemaResult, _) = JsonSchemaValidator.validateAndGetNode(jsonString, SchemaType.ID_REGISTRY)
            if (!schemaResult.isValid) {
                val details = schemaResult.errors.joinToString("; ") { "${it.path}: ${it.message}" }
                throw IllegalStateException("JSON-Schema-Validierung fehlgeschlagen vor dem Schreiben: $details")
            }

            val targetDir = file.absoluteFile.parentFile ?: File(".")
            if (!targetDir.exists()) {
                if (!targetDir.mkdirs()) {
                    throw IOException("Zielverzeichnis konnte nicht erstellt werden: ${targetDir.absolutePath}")
                }
            }

            val tempFile = File.createTempFile("id_registry_", ".tmp", targetDir)
            try {
                FileOutputStream(tempFile).use { fos ->
                    fos.write(jsonString.toByteArray(Charsets.UTF_8))
                    fos.flush()
                    fos.fd.sync()
                }

                Files.move(
                    tempFile.toPath(),
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (e: AtomicMoveNotSupportedException) {
                if (tempFile.exists()) tempFile.delete()
                throw IllegalStateException("Atomares Verschieben wird auf diesem Dateisystem nicht unterstützt.", e)
            } catch (e: Exception) {
                if (tempFile.exists()) tempFile.delete()
                throw IOException("Fehler beim atomaren Ersetzen der Registry-Datei '${file.absolutePath}': ${e.message}", e)
            }

            this.bandsMap.clear()
            this.bandsMap.putAll(candidateBandsMap)
            this.eventsMap.clear()
            this.eventsMap.putAll(candidateEventsMap)
        }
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
        private val PATH_LOCKS = ConcurrentHashMap<String, Any>()

        fun getPathLock(file: File): Any {
            return PATH_LOCKS.computeIfAbsent(file.canonicalPath) { Any() }
        }

        fun detectCorruptedState(bands: List<RegisteredBandIdentity>, events: List<RegisteredEventIdentity>): List<String> {
            val issues = mutableListOf<String>()
            val bandIdsSeen = mutableSetOf<String>()
            val eventIdsSeen = mutableSetOf<String>()
            val mbIdsSeen = mutableSetOf<String>()
            val spIdsSeen = mutableSetOf<String>()
            val wdIdsSeen = mutableSetOf<String>()
            val intKeysSeen = mutableSetOf<String>()
            val logicalEventsSeen = mutableSetOf<EventIdentityKey>()
            val validBandIds = bands.map { it.bandId }.toSet()

            for (b in bands) {
                if (b.bandId.isBlank()) issues.add("Band mit leerer ID gefunden.")
                if (b.canonicalName.isBlank()) issues.add("Band '${b.bandId}' hat leeren kanonischen Namen.")
                if (b.bandId.startsWith("conflict_")) issues.add("Reservierte Konflikt-ID '${b.bandId}' im persistenten Bestand gefunden.")
                if (bandIdsSeen.contains(b.bandId)) issues.add("Doppelte Band-ID '${b.bandId}' im Register.")
                bandIdsSeen.add(b.bandId)

                val cleanMbId = b.musicBrainzId?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
                val cleanSpId = b.spotifyId?.trim()?.takeIf { it.isNotBlank() }
                val cleanWdId = b.wikidataId?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
                val cleanIntKey = b.internalSourceKey?.trim()?.takeIf { it.isNotBlank() }

                val hasAnyId = !cleanIntKey.isNullOrBlank() || !cleanMbId.isNullOrBlank() ||
                    !cleanSpId.isNullOrBlank() || !cleanWdId.isNullOrBlank()

                if (!hasAnyId) {
                    issues.add("Band '${b.bandId}' hat keinen internen oder externen Identitätsschlüssel.")
                }

                if (!cleanMbId.isNullOrBlank()) {
                    if (mbIdsSeen.contains(cleanMbId)) issues.add("Doppelte MusicBrainz-ID '$cleanMbId' bei mehreren Bands.")
                    mbIdsSeen.add(cleanMbId)
                }
                if (!cleanSpId.isNullOrBlank()) {
                    if (spIdsSeen.contains(cleanSpId)) issues.add("Doppelte Spotify-ID '$cleanSpId' bei mehreren Bands.")
                    spIdsSeen.add(cleanSpId)
                }
                if (!cleanWdId.isNullOrBlank()) {
                    if (wdIdsSeen.contains(cleanWdId)) issues.add("Doppelte Wikidata-ID '$cleanWdId' bei mehreren Bands.")
                    wdIdsSeen.add(cleanWdId)
                }
                if (!cleanIntKey.isNullOrBlank()) {
                    if (intKeysSeen.contains(cleanIntKey)) issues.add("Doppelter interner Schlüssel '$cleanIntKey' bei mehreren Bands.")
                    intKeysSeen.add(cleanIntKey)
                }
            }

            for (e in events) {
                if (e.eventId.isBlank()) issues.add("Event mit leerer ID gefunden.")
                if (e.eventId.startsWith("conflict_")) issues.add("Reservierte Konflikt-ID '${e.eventId}' im persistenten Bestand gefunden.")
                if (eventIdsSeen.contains(e.eventId)) issues.add("Doppelte Event-ID '${e.eventId}' im Register.")
                eventIdsSeen.add(e.eventId)

                val identityKey = EventIdentityKey(
                    festivalId = e.festivalId.lowercase(),
                    bandId = e.bandId,
                    type = e.type,
                    slotIndex = e.slotIndex
                )
                if (logicalEventsSeen.contains(identityKey)) {
                    issues.add("Doppelte logische Event-Identität ($identityKey) im Register.")
                }
                logicalEventsSeen.add(identityKey)

                if (!validBandIds.contains(e.bandId)) {
                    issues.add("Event '${e.eventId}' referenziert nicht existierende Band-ID '${e.bandId}'.")
                }
                if (e.festivalId.isBlank()) {
                    issues.add("Event '${e.eventId}' hat leere Festival-ID.")
                }
                if (e.slotIndex < 1) {
                    issues.add("Event '${e.eventId}' hat ungültigen Slot-Index ${e.slotIndex} < 1.")
                }
            }

            return issues
        }

        fun loadFromFile(file: File): CentralIdRegistry {
            if (!file.exists()) {
                throw IllegalArgumentException("Registry-Datei '${file.absolutePath}' existiert nicht.")
            }
            return fromJsonString(file.readText(Charsets.UTF_8))
        }

        fun fromJsonString(jsonString: String): CentralIdRegistry {
            val (schemaResult, jsonNode) = JsonSchemaValidator.validateAndGetNode(jsonString, SchemaType.ID_REGISTRY)
            if (!schemaResult.isValid || jsonNode == null) {
                val errorDetails = schemaResult.errors.joinToString("; ") { "${it.path}: ${it.message}" }
                if (errorDetails.contains("version")) {
                    throw IllegalArgumentException("Nicht unterstützte Registerversion: Schema-Validierungsfehler ($errorDetails)")
                }
                throw IllegalArgumentException("Beschädigtes Register beim Laden: Schema-Validierungsfehler ($errorDetails)")
            }

            val version = jsonNode.get("version").asInt()
            if (version != 1) {
                throw IllegalArgumentException("Nicht unterstützte Registerversion: $version")
            }

            val bandsList = mutableListOf<RegisteredBandIdentity>()
            val bandsArrayNode = jsonNode.get("bands")
            if (bandsArrayNode != null && bandsArrayNode.isArray) {
                bandsArrayNode.forEach { bObj ->
                    val aliases = mutableListOf<String>()
                    bObj.get("knownAliases")?.forEach { aliases.add(it.asText()) }

                    bandsList.add(
                        RegisteredBandIdentity(
                            bandId = bObj.get("bandId").asText(),
                            canonicalName = bObj.get("canonicalName").asText().trim(),
                            countryCode = bObj.get("countryCode")?.takeIf { !it.isNull }?.asText()?.trim()?.uppercase()?.takeIf { it.isNotBlank() },
                            internalSourceKey = bObj.get("internalSourceKey")?.takeIf { !it.isNull }?.asText()?.trim()?.takeIf { it.isNotBlank() },
                            musicBrainzId = bObj.get("musicBrainzId")?.takeIf { !it.isNull }?.asText()?.trim()?.lowercase()?.takeIf { it.isNotBlank() },
                            spotifyId = bObj.get("spotifyId")?.takeIf { !it.isNull }?.asText()?.trim()?.takeIf { it.isNotBlank() },
                            wikidataId = bObj.get("wikidataId")?.takeIf { !it.isNull }?.asText()?.trim()?.uppercase()?.takeIf { it.isNotBlank() },
                            knownAliases = Collections.unmodifiableList(ArrayList(aliases.map { it.trim() }.filter { it.isNotBlank() })),
                            requiresManualReview = bObj.get("requiresManualReview")?.asBoolean() ?: false,
                            reviewReason = bObj.get("reviewReason")?.takeIf { !it.isNull }?.asText()?.trim(),
                        )
                    )
                }
            }

            val eventsList = mutableListOf<RegisteredEventIdentity>()
            val eventsArrayNode = jsonNode.get("events")
            if (eventsArrayNode != null && eventsArrayNode.isArray) {
                eventsArrayNode.forEach { eObj ->
                    eventsList.add(
                        RegisteredEventIdentity(
                            eventId = eObj.get("eventId").asText(),
                            festivalId = eObj.get("festivalId").asText(),
                            bandId = eObj.get("bandId").asText(),
                            type = EventType.valueOf(eObj.get("type").asText()),
                            slotIndex = eObj.get("slotIndex").asInt(),
                        )
                    )
                }
            }

            val issues = detectCorruptedState(bandsList, eventsList)
            if (issues.isNotEmpty()) {
                throw IllegalArgumentException("Beschädigtes Register beim Laden: ${issues.joinToString("; ")}")
            }

            return CentralIdRegistry(version = version, initialBands = bandsList, initialEvents = eventsList)
        }
    }
}

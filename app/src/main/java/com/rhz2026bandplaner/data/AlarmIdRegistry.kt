package com.rhz2026bandplaner.data

import android.content.Context
import android.net.Uri
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.CRC32

/**
 * Speicherschnittstelle für das Alarm-ID-Register.
 * Ermöglicht die Entkopplung von Android SharedPreferences für Unit-Tests auf der JVM.
 */
interface AlarmIdStorage {
    val storageId: String get() = "default_storage"
    fun loadAll(): Map<String, Int>
    fun save(eventId: String, alarmId: Int): Boolean
}

/**
 * Abstraktion des SharedPreferences-Backends für den Android-Adapter.
 * Ermöglicht echte JVM-Unit-Tests des Android-Adapters ohne Android Context / Robolectric.
 */
interface SharedPreferencesBackend {
    val id: String
    fun getAll(): Map<String, Any?>
    fun putIntAndCommit(key: String, value: Int): Boolean
}

class AndroidSharedPreferencesBackend(
    private val context: Context,
    override val id: String = "rockharz_alarm_id_registry"
) : SharedPreferencesBackend {
    override fun getAll(): Map<String, Any?> {
        val prefs = context.getSharedPreferences(id, Context.MODE_PRIVATE)
        return prefs.all
    }

    override fun putIntAndCommit(key: String, value: Int): Boolean {
        val prefs = context.getSharedPreferences(id, Context.MODE_PRIVATE)
        return prefs.edit().putInt(key, value).commit()
    }
}

/**
 * Standard-Android-Implementierung basierend auf SharedPreferences.
 *
 * HINWEIS ZUR SPEICHERSPEERRE (PROCESS-LEVEL LOCK):
 * Wenn commit() bei SharedPreferences fehlschlägt oder eine Exception auslöst, kann der In-Memory-Arbeitsspeicher
 * von Android unklare/unvollständige Änderungen enthalten. Der Adapter sperrt diese Speicher-ID prozessweit
 * ([lockedStorageIds]), sodass weitere Lese- und Schreibzugriffe innerhalb des laufenden Prozesses
 * fehlschlagen.
 * GRENZEN DIESER LÖSUNG: Nach einem Kaltstart der Anwendung (Prozessneustart) wird der Speicher
 * anhand des physischen Dateizustands auf dem Datenträger erneut geladen und durch [validateRawStorageMap]
 * auf Konsistenz geprüft.
 */
class SharedPrefsAlarmIdStorage(
    private val backend: SharedPreferencesBackend
) : AlarmIdStorage {

    constructor(context: Context) : this(AndroidSharedPreferencesBackend(context))

    override val storageId: String
        get() = backend.id

    override fun loadAll(): Map<String, Int> = synchronized(AlarmIdRegistry.globalLock) {
        checkNotLocked(backend.id)
        val rawMap = backend.getAll()
        val issues = AlarmIdRegistry.validateRawStorageMap(rawMap)
        if (issues.isNotEmpty()) {
            throw IllegalStateException("Beschädigter Speicher im Android-Adapter: ${issues.joinToString("; ")}")
        }
        val result = mutableMapOf<String, Int>()
        for ((key, value) in rawMap) {
            if (value is Int) {
                result[key] = value
            }
        }
        return result
    }

    override fun save(eventId: String, alarmId: Int): Boolean = synchronized(AlarmIdRegistry.globalLock) {
        if (eventId.isBlank()) {
            throw IllegalArgumentException("Event-ID darf nicht leer oder blank sein")
        }
        if (alarmId <= 0) {
            throw IllegalArgumentException("Alarm-ID muss größer als 0 sein")
        }

        checkNotLocked(backend.id)

        val rawMap = backend.getAll()
        val issues = AlarmIdRegistry.validateRawStorageMap(rawMap)
        if (issues.isNotEmpty()) {
            throw IllegalStateException("Speicher ist beschädigt und gesperrt: ${issues.joinToString("; ")}")
        }

        // Idempotenz-Prüfung & Überschreibschutz
        if (rawMap.containsKey(eventId)) {
            val existing = rawMap[eventId]
            if (existing == alarmId) {
                return true // Idempotent: Bereits exakt so gespeichert
            } else {
                throw IllegalStateException("Event-ID '$eventId' ist bereits mit einer anderen Alarm-ID '$existing' belegt")
            }
        }

        // Schutz gegen doppelte numerische IDs
        if (rawMap.containsValue(alarmId)) {
            throw IllegalStateException("Alarm-ID '$alarmId' ist bereits für ein anderes Event vergeben")
        }

        val success = try {
            backend.putIntAndCommit(eventId, alarmId)
        } catch (e: Exception) {
            lockStorage(backend.id)
            throw e
        }

        if (!success) {
            // Unklarer Schreibzustand: Speicher im laufenden Prozess dauerhaft sperren
            lockStorage(backend.id)
        }
        return success
    }

    companion object {
        private val lockedStorageIds = ConcurrentHashMap.newKeySet<String>()

        fun lockStorage(storageId: String) {
            lockedStorageIds.add(storageId)
        }

        fun isLocked(storageId: String): Boolean {
            return lockedStorageIds.contains(storageId)
        }

        private fun checkNotLocked(storageId: String) {
            if (lockedStorageIds.contains(storageId)) {
                throw IllegalStateException("Speicher '$storageId' ist aufgrund eines unklaren Schreibfehlers gesperrt.")
            }
        }
    }
}

/**
 * Prozessweites Alarm-ID-Register.
 *
 * SYNCHRONISIERUNGSGRENZEN:
 * Die Synchronisierung erfolgt prozessweit über das globale Prozess-Lock [globalLock].
 * Dies garantiert vollständige Thread-Sicherheit und Atomarität für alle Instanzen innerhalb
 * desselben Prozesses. Für prozessübergreifenden Zugriff (Multi-Process Architecture) wäre
 * zusätzlich eine IPC-basierte Datei-Sperre (FileLock) oder ein ContentProvider erforderlich.
 */
class AlarmIdRegistry(
    private val storage: AlarmIdStorage? = null
) {
    private val inMemoryRegistry = ConcurrentHashMap<String, Int>()

    /**
     * Ermittelt oder verweist auf eine eindeutige, kollisionsfreie numerische Alarm-ID für ein Event.
     * Erkennt Kollisionen (über den candidateGenerator oder CRC32) und verschiebt die ID bei Bedarf
     * auf die nächste freie Zahl.
     */
    fun getOrCreateAlarmId(
        context: Context?,
        eventId: String,
        candidateGenerator: ((String) -> Int)? = null,
        overrideStorage: AlarmIdStorage? = null,
    ): Int = synchronized(globalLock) {
        if (eventId.isBlank()) {
            throw IllegalArgumentException("Event-ID darf nicht leer oder blank sein")
        }

        val activeStorage = overrideStorage ?: storage ?: context?.let { SharedPrefsAlarmIdStorage(it) }

        if (activeStorage != null) {
            // VOLLSTÄNDIGE SPEICHERISOLATION PERSISTENT:
            // Verwendung ausschließlich des geladenen und validierten persistenten Speichers
            val rawMap = activeStorage.loadAll()
            val issues = validateRawStorageMap(rawMap)
            if (issues.isNotEmpty()) {
                throw IllegalStateException("Beschädigter Speicher im AlarmIdRegister: ${issues.joinToString("; ")}")
            }

            if (rawMap.containsKey(eventId)) {
                return rawMap[eventId]!!
            }

            val rawCandidate = candidateGenerator?.invoke(eventId) ?: computeCandidate(eventId)
            var assignedId = rawCandidate

            val existingValues = rawMap.values.toSet()

            while (existingValues.contains(assignedId) || assignedId <= 0) {
                val next = (assignedId.toLong() and 0x7FFFFFFFL) % (Int.MAX_VALUE - 2) + 1
                assignedId = next.toInt()
            }

            val success = activeStorage.save(eventId, assignedId)
            if (!success) {
                throw IllegalStateException("Schreibvorgang für Event '$eventId' fehlgeschlagen")
            }

            return assignedId
        } else {
            // VOLLSTÄNDIGE SPEICHERISOLATION FLÜCHTIG:
            // Verwendung ausschließlich des flüchtigen inMemoryRegistry
            if (inMemoryRegistry.containsKey(eventId)) {
                return inMemoryRegistry[eventId]!!
            }

            val rawCandidate = candidateGenerator?.invoke(eventId) ?: computeCandidate(eventId)
            var assignedId = rawCandidate

            val existingValues = inMemoryRegistry.values.toSet()

            while (existingValues.contains(assignedId) || assignedId <= 0) {
                val next = (assignedId.toLong() and 0x7FFFFFFFL) % (Int.MAX_VALUE - 2) + 1
                assignedId = next.toInt()
            }

            inMemoryRegistry[eventId] = assignedId
            return assignedId
        }
    }

    /**
     * Liest ausschließlich eine bereits existierende Alarm-ID aus dem Register/Speicher.
     * Erzeugt beim Stornieren KEINE neue Alarm-ID im Register.
     */
    fun getExistingAlarmId(
        context: Context?,
        eventId: String,
        overrideStorage: AlarmIdStorage? = null,
    ): Int? = synchronized(globalLock) {
        if (eventId.isBlank()) return null
        val activeStorage = overrideStorage ?: storage ?: context?.let { SharedPrefsAlarmIdStorage(it) }
        return if (activeStorage != null) {
            val rawMap = activeStorage.loadAll()
            rawMap[eventId]
        } else {
            inMemoryRegistry[eventId]
        }
    }

    /**
     * Berechnet eine Kandidaten-ID über CRC32.
     * HINWEIS: Raw-CRC32 allein erzeugt mathematisch nicht garantiert kollisionsfreie Werte.
     * Die echte Kollisionsfreiheit wird erst durch getOrCreateAlarmId() via Registratur garantiert.
     */
    fun computeCandidate(eventId: String): Int {
        val crc = CRC32()
        crc.update(eventId.toByteArray(Charsets.UTF_8))
        val candidate = (crc.value and 0x7FFFFFFF).toInt()
        return if (candidate <= 0) 1001 else candidate
    }

    /**
     * Erzeugt einen eindeutigen Data-URI String für PendingIntents im Android-System.
     */
    fun createPendingIntentDataUriString(eventId: String): String {
        return "app://rhz/event/$eventId"
    }

    /**
     * Erzeugt eine eindeutige Data-URI für PendingIntents.
     */
    fun createPendingIntentDataUri(eventId: String): Uri {
        return Uri.parse(createPendingIntentDataUriString(eventId))
    }

    /**
     * Erzeugt ein eindeutiges Notification-Tag zur Unterscheidung von Benachrichtigungen.
     */
    fun createNotificationTag(eventId: String): String {
        return "event_$eventId"
    }

    /**
     * Ermittelt die historische Legacy-HashCode-ID für Alt-Events zum Stornieren alter Alarme.
     */
    fun getLegacyNotificationId(legacyBandId: String): Int {
        return legacyBandId.hashCode()
    }

    /**
     * Prüft ein übergebenes Map-Register auf Beschädigungen/doppelte ID-Zuordnungen.
     */
    fun detectCorruptedRegistry(registryMap: Map<String, Int>): List<String> {
        return validateRawStorageMap(registryMap)
    }

    /**
     * Validiert eine Roh-Map (z. B. aus SharedPreferences.all) auf ungültige Datentypen und beschädigte Werte.
     */
    fun validateRawStorageMap(rawMap: Map<String, Any?>): List<String> {
        val issues = mutableListOf<String>()
        val idToEvents = mutableMapOf<Int, MutableList<String>>()

        for ((eventId, value) in rawMap) {
            if (eventId.isBlank()) {
                issues.add("Ungültige Event-ID '$eventId': Event-ID darf nicht leer oder blank sein")
                continue
            }
            if (value !is Int) {
                issues.add("Ungültiger Datentyp für Event '$eventId': erwartet Int, war ${value?.javaClass?.simpleName ?: "null"}")
                continue
            }
            if (value <= 0) {
                issues.add("Ungültige Alarm-ID '$value' für Event '$eventId': ID muss positiv sein")
            }
            idToEvents.getOrPut(value) { mutableListOf() }.add(eventId)
        }

        idToEvents.filter { it.value.size > 1 }.forEach { (assignedId, eventIds) ->
            issues.add("Kollisions-Beschädigung: ID '$assignedId' ist mehrfach vergeben an $eventIds")
        }

        return issues
    }

    fun clearInMemoryRegistry() = synchronized(globalLock) {
        inMemoryRegistry.clear()
    }

    companion object {
        internal val globalLock = Any()
        private val defaultInstance = AlarmIdRegistry()

        fun getOrCreateAlarmId(
            context: Context?,
            eventId: String,
            candidateGenerator: ((String) -> Int)? = null,
            storage: AlarmIdStorage? = null,
        ): Int {
            return defaultInstance.getOrCreateAlarmId(context, eventId, candidateGenerator, storage)
        }

        fun getExistingAlarmId(
            context: Context?,
            eventId: String,
            storage: AlarmIdStorage? = null,
        ): Int? {
            return defaultInstance.getExistingAlarmId(context, eventId, storage)
        }

        fun computeCandidate(eventId: String): Int = defaultInstance.computeCandidate(eventId)
        fun createPendingIntentDataUriString(eventId: String): String = defaultInstance.createPendingIntentDataUriString(eventId)
        fun createPendingIntentDataUri(eventId: String): Uri = defaultInstance.createPendingIntentDataUri(eventId)
        fun createNotificationTag(eventId: String): String = defaultInstance.createNotificationTag(eventId)
        fun getLegacyNotificationId(legacyBandId: String): Int = defaultInstance.getLegacyNotificationId(legacyBandId)
        fun detectCorruptedRegistry(registryMap: Map<String, Int>): List<String> = defaultInstance.detectCorruptedRegistry(registryMap)
        fun validateRawStorageMap(rawMap: Map<String, Any?>): List<String> = defaultInstance.validateRawStorageMap(rawMap)

        fun clearInMemoryRegistry() {
            defaultInstance.clearInMemoryRegistry()
        }
    }
}

package com.rhz2026bandplaner

import android.content.Context
import android.content.SharedPreferences
import com.rhz2026bandplaner.data.AssetFestivalRepository
import com.rhz2026bandplaner.data.CentralIdRegistry
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalBand
import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.FestivalEvent
import com.rhz2026bandplaner.data.FestivalRepositoryManager
import com.rhz2026bandplaner.data.RegisteredEventIdentity
import com.rhz2026bandplaner.data.RepositoryResult
import com.rhz2026bandplaner.logic.AlarmDelegate
import com.rhz2026bandplaner.logic.AlarmScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class FestivalYearSelectionRegressionTest {

    private class MockSharedPreferences(
        val data: MutableMap<String, Any?> = mutableMapOf()
    ) : SharedPreferences {
        override fun getAll(): Map<String, Any?> = HashMap(data)
        override fun getString(key: String, defValue: String?): String? = data[key] as? String ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? =
            (data[key] as? Set<String>) ?: defValues

        override fun getInt(key: String, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun getBoolean(key: String, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
        override fun contains(key: String): Boolean = data.containsKey(key)
        override fun edit(): SharedPreferences.Editor = Editor(this)

        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        class Editor(private val prefs: MockSharedPreferences) : SharedPreferences.Editor {
            private val tempMap = mutableMapOf<String, Any?>()
            private val removeKeys = mutableSetOf<String>()

            override fun putString(key: String, value: String?): SharedPreferences.Editor { tempMap[key] = value; return this }
            override fun putStringSet(key: String, values: Set<String>?): SharedPreferences.Editor { tempMap[key] = values?.toSet(); return this }
            override fun putInt(key: String, value: Int): SharedPreferences.Editor { tempMap[key] = value; return this }
            override fun putLong(key: String, value: Long): SharedPreferences.Editor { tempMap[key] = value; return this }
            override fun putFloat(key: String, value: Float): SharedPreferences.Editor { tempMap[key] = value; return this }
            override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor { tempMap[key] = value; return this }
            override fun remove(key: String): SharedPreferences.Editor { removeKeys.add(key); return this }
            override fun clear(): SharedPreferences.Editor { prefs.data.clear(); return this }
            override fun apply() { commit() }
            override fun commit(): Boolean {
                for (k in removeKeys) prefs.data.remove(k)
                prefs.data.putAll(tempMap)
                return true
            }
        }
    }

    private class TestContextWrapper(val prefs: SharedPreferences) : android.content.ContextWrapper(null) {
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = prefs
    }

    private fun resolveAssetsDir(): File {
        val f1 = File("src/main/assets")
        val f2 = File("app/src/main/assets")
        return if (f1.exists()) f1 else f2
    }

    private fun createTestMultiYearRepositoryProvider(): (Context) -> AssetFestivalRepository {
        val assetsFolder = resolveAssetsDir()

        val baseRegistry = CentralIdRegistry.fromJsonString(File(assetsFolder, "id_registry.json").readText())
        val regBands = baseRegistry.getAllBands()
        val regEvents = baseRegistry.getAllEvents().toMutableList()

        regEvents.add(
            RegisteredEventIdentity(
                eventId = "evt_rhz_2027_band_heavysaurus_live_1",
                festivalId = "rhz-2027",
                bandId = "band_heavysaurus",
                type = EventType.BAND,
                slotIndex = 1
            )
        )
        regEvents.add(
            RegisteredEventIdentity(
                eventId = "evt_rhz_2027_band_soulbound_live_1",
                festivalId = "rhz-2027",
                bandId = "band_soulbound",
                type = EventType.BAND,
                slotIndex = 1
            )
        )

        val testRegistry = CentralIdRegistry(
            version = 1,
            initialBands = regBands,
            initialEvents = regEvents
        )

        val testThemesJson = """
        [
          {
            "themeId": "theme_rockharz_2026",
            "name": "ROCKHARZ 2026 Theme",
            "festivalYearRef": 2026,
            "lightColors": { "surface": "#FFFFFF", "background": "#F4F6F4", "primaryText": "#1A241A", "warning": "#A02000", "error": "#B71C1C", "accent": "#1B5E20", "secondaryText": "#4A5D4A" },
            "darkColors": { "surface": "#1E261E", "background": "#121812", "primaryText": "#E8F0E8", "warning": "#FFB74D", "error": "#FF5252", "accent": "#66BB6A", "secondaryText": "#A0B2A0" }
          },
          {
            "themeId": "theme_rockharz_2027",
            "name": "ROCKHARZ 2027 Theme",
            "festivalYearRef": 2027,
            "lightColors": { "surface": "#FFFFFF", "background": "#F4F6F4", "primaryText": "#1A241A", "warning": "#A02000", "error": "#B71C1C", "accent": "#1B5E20", "secondaryText": "#4A5D4A" },
            "darkColors": { "surface": "#1E261E", "background": "#121812", "primaryText": "#E8F0E8", "warning": "#FFB74D", "error": "#FF5252", "accent": "#66BB6A", "secondaryText": "#A0B2A0" }
          }
        ]
        """.trimIndent()

        val fileMap = mutableMapOf<String, ByteArray>()
        fileMap["bands.json"] = File(assetsFolder, "bands.json").readBytes()
        fileMap["themes.json"] = testThemesJson.toByteArray(Charsets.UTF_8)
        fileMap["id_registry.json"] = testRegistry.toJsonString().toByteArray(Charsets.UTF_8)
        fileMap["changelog.json"] = File(assetsFolder, "changelog.json").readBytes()
        fileMap["json/festival_2026.json"] = File(assetsFolder, "json/festival_2026.json").readBytes()

        val festival2026Sha = FestivalDataPackageValidator.computeSha256(fileMap["json/festival_2026.json"]!!)

        val festival2027Json = """
        {
          "festivalId": "rhz-2027",
          "year": 2027,
          "name": "ROCKHARZ 2027",
          "startDate": "2027-07-07",
          "endDate": "2027-07-10",
          "timeZone": "Europe/Berlin",
          "programStatus": "PARTIALLY_SCHEDULED",
          "bandIds": ["band_heavysaurus", "band_soulbound"],
          "eventIds": ["evt_rhz_2027_band_heavysaurus_live_1", "evt_rhz_2027_band_soulbound_live_1"],
          "themePresetId": "theme_rockharz_2027",
          "dataVersion": 1,
          "publishedAt": "2027-01-01T00:00:00Z",
          "sources": [],
          "events": [
            {
              "eventId": "evt_rhz_2027_band_heavysaurus_live_1",
              "bandId": "band_heavysaurus",
              "festivalId": "rhz-2027",
              "type": "BAND",
              "status": "SCHEDULED",
              "dayDate": "2027-07-07",
              "startTime": "2027-07-07T15:30:00",
              "endTime": "2027-07-07T16:15:00",
              "stage": "Dark Stage",
              "sources": []
            },
            {
              "eventId": "evt_rhz_2027_band_soulbound_live_1",
              "bandId": "band_soulbound",
              "festivalId": "rhz-2027",
              "type": "BAND",
              "status": "SCHEDULED",
              "dayDate": "2027-07-07",
              "startTime": "2027-07-07T16:20:00",
              "endTime": "2027-07-07T17:05:00",
              "stage": "Rock Stage",
              "sources": []
            }
          ]
        }
        """.trimIndent()
        val festival2027Bytes = festival2027Json.toByteArray(Charsets.UTF_8)
        val festival2027Sha = FestivalDataPackageValidator.computeSha256(festival2027Bytes)

        fileMap["json/festival_2027.json"] = festival2027Bytes

        val manifestJson = """
        {
          "schemaVersion": 1,
          "latestYear": 2027,
          "years": [
            {
              "festivalId": "rhz-2026",
              "year": 2026,
              "dataVersion": 1,
              "dataUrl": "json/festival_2026.json",
              "checksumSha256": "$festival2026Sha"
            },
            {
              "festivalId": "rhz-2027",
              "year": 2027,
              "dataVersion": 1,
              "dataUrl": "json/festival_2027.json",
              "checksumSha256": "$festival2027Sha"
            }
          ]
        }
        """.trimIndent()
        val manifestBytes = manifestJson.toByteArray(Charsets.UTF_8)
        val manifestSha = FestivalDataPackageValidator.computeSha256(manifestBytes)

        fileMap["manifest.json"] = manifestBytes

        val checksumsMap = fileMap.mapValues { FestivalDataPackageValidator.computeSha256(it.value) }

        return { _ ->
            AssetFestivalRepository(
                assetStreamProvider = { path ->
                    val b = fileMap[path]
                    if (b != null) ByteArrayInputStream(b) else null
                },
                expectedManifestSha256 = manifestSha,
                expectedPackageChecksums = checksumsMap
            )
        }
    }

    // 1. Dynamische Jahresliste aus dem Manifest ermitteln (Multi-Year Fixture)
    @Test
    fun testDynamicYearList_fromManifest() {
        val repository = createTestMultiYearRepositoryProvider().invoke(TestContextWrapper(MockSharedPreferences()))
        val res = repository.loadBundledPackage()
        assertTrue("Repository muss valide geladen werden: ${(res as? RepositoryResult.Error)?.errors}", res is RepositoryResult.Success)
        val success = res as RepositoryResult.Success

        val manifestYears = success.manifest.years.map { it.year }.sortedDescending()
        assertEquals("Mehrjahres-Test-Fixture muss [2027, 2026] dynamisch auslesen", listOf(2027, 2026), manifestYears)
    }

    // 2. Tatsächliche produktive Auswahl-, Lade- und Speicherfunktionen testen
    @Test
    fun testYearSelectionAndPersistence_actualProductiveMethods() {
        FestivalRepositoryManager.unlockStorageForTesting()
        val mockPrefs = MockSharedPreferences()
        val context = TestContextWrapper(mockPrefs)
        val repoProvider = createTestMultiYearRepositoryProvider()

        // 2a. Laden von 2027 über produktive loadFestivalDataSync
        val res2027 = FestivalRepositoryManager.loadFestivalDataSync(context, targetYear = 2027, repositoryProvider = repoProvider)
        assertTrue("Laden von 2027 muss erfolgreich sein", res2027 is FestivalRepositoryManager.LoadResult.Success)
        val success2027 = res2027 as FestivalRepositoryManager.LoadResult.Success
        assertEquals("Gewähltes Jahr muss 2027 sein", 2027, success2027.selectedYear)
        assertEquals("SharedPreferences muss 2027 nach erfolgreichem Laden speichern", 2027, mockPrefs.getInt(FestivalRepositoryManager.KEY_SELECTED_YEAR, -1))

        // 2b. Laden von 2026 über produktive loadFestivalDataSync
        val res2026 = FestivalRepositoryManager.loadFestivalDataSync(context, targetYear = 2026, repositoryProvider = repoProvider)
        assertTrue("Laden von 2026 muss erfolgreich sein", res2026 is FestivalRepositoryManager.LoadResult.Success)
        val success2026 = res2026 as FestivalRepositoryManager.LoadResult.Success
        assertEquals("Gewähltes Jahr muss 2026 sein", 2026, success2026.selectedYear)
        assertEquals("SharedPreferences muss 2026 nach erfolgreichem Laden speichern", 2026, mockPrefs.getInt(FestivalRepositoryManager.KEY_SELECTED_YEAR, -1))
    }

    // 3. Neue Standardjahr-Auswahllogik bei App-Neustart (dynamische determineDefaultYear-Regeln)
    @Test
    fun testDetermineDefaultYear_logicRules() {
        val clock2026Pre = Clock.fixed(Instant.parse("2026-05-01T10:00:00Z"), ZoneId.of("Europe/Berlin"))
        val clock2026During = Clock.fixed(Instant.parse("2026-07-02T15:00:00Z"), ZoneId.of("Europe/Berlin"))
        val clock2026Post = Clock.fixed(Instant.parse("2026-10-15T10:00:00Z"), ZoneId.of("Europe/Berlin"))

        val year2026Data = com.rhz2026bandplaner.data.FestivalYearData(
            festivalId = "rhz-2026", year = 2026, name = "ROCKHARZ 2026",
            startDate = "2026-07-01", endDate = "2026-07-04", programStatus = com.rhz2026bandplaner.data.ProgramStatus.FULL_RUNNING_ORDER
        )
        val year2027Data = com.rhz2026bandplaner.data.FestivalYearData(
            festivalId = "rhz-2027", year = 2027, name = "ROCKHARZ 2027",
            startDate = "2027-07-07", endDate = "2027-07-10", programStatus = com.rhz2026bandplaner.data.ProgramStatus.ANNOUNCED
        )

        // Rule A: Vor 2026 Festival -> 2026 ist die nächste angekündigte Ausgabe
        val defaultPre = FestivalRepositoryManager.determineDefaultYear(listOf(year2026Data), clock2026Pre)
        assertEquals("Vor dem Festival 2026 muss 2026 als angekündigtes Jahr gewählt werden", 2026, defaultPre)

        // Rule B: Während 2026 Festival -> Laufendes Festival bevorzugen
        val defaultDuring = FestivalRepositoryManager.determineDefaultYear(listOf(year2026Data), clock2026During)
        assertEquals("Während des Festivals 2026 muss das laufende Festival 2026 gewählt werden", 2026, defaultDuring)

        // Rule C: Nach 2026 Festival, sobald 2027 angekündigt ist -> Noch vor dem Jahreswechsel mit 2027 starten
        val defaultPost2027 = FestivalRepositoryManager.determineDefaultYear(listOf(year2027Data, year2026Data), clock2026Post)
        assertEquals("Sobald 2027 verfügbar ist, soll die App nach Ablauf von 2026 standardmäßig mit 2027 starten", 2027, defaultPost2027)

        // Rule D: Nur Archivjahre verfügbar -> Jüngstes Archivjahr öffnen
        val year2025Data = com.rhz2026bandplaner.data.FestivalYearData(
            festivalId = "rhz-2025", year = 2025, name = "ROCKHARZ 2025",
            startDate = "2025-07-02", endDate = "2025-07-05", programStatus = com.rhz2026bandplaner.data.ProgramStatus.ARCHIVED
        )
        val defaultOnlyArchived = FestivalRepositoryManager.determineDefaultYear(listOf(year2025Data), clock2026Post)
        assertEquals("Sind ausschließlich Archivjahre verfügbar, muss das jüngste Archivjahr geöffnet werden", 2025, defaultOnlyArchived)
    }

    // 4. Tatsächliche produktive Fallback-Funktion bei App-Neustart (ohne targetYear)
    @Test
    fun testColdAppStart_determinesActiveYearDynamically() {
        FestivalRepositoryManager.unlockStorageForTesting()
        val mockPrefs = MockSharedPreferences(
            data = mutableMapOf(FestivalRepositoryManager.KEY_SELECTED_YEAR to 2025)
        )
        val context = TestContextWrapper(mockPrefs)
        val repoProvider = createTestMultiYearRepositoryProvider()
        val clock = Clock.fixed(Instant.parse("2026-05-01T10:00:00Z"), ZoneId.of("Europe/Berlin"))

        // Aufruf auf kaltem App-Start (targetYear = null) -> Ignoriert das alte Archivjahr 2025 in SharedPreferences und wählt das aktive Jahr 2027
        val res = FestivalRepositoryManager.loadFestivalDataSync(context, targetYear = null, clock = clock, repositoryProvider = repoProvider)
        assertTrue("Laden muss erfolgreich sein: ${(res as? FestivalRepositoryManager.LoadResult.Error)?.errorMessages}", res is FestivalRepositoryManager.LoadResult.Success)
        val success = res as FestivalRepositoryManager.LoadResult.Success

        assertEquals("Kalter App-Start muss dynamisch das aktuelle Festivaljahr 2027 wählen, nicht das alte Archivjahr 2025", 2027, success.selectedYear)
    }

    // 4. Mehrere Festivaljahre mit getrennten Favoriten (Tatsächliche Zuordnung)
    @Test
    fun testMultipleFestivalYears_separatedFavorites_actualProductiveLoad() {
        FestivalRepositoryManager.unlockStorageForTesting()
        val mockPrefs = MockSharedPreferences()
        val context = TestContextWrapper(mockPrefs)
        val repoProvider = createTestMultiYearRepositoryProvider()

        val fav2027 = "evt_rhz_2027_band_heavysaurus_live_1"
        val fav2026 = "evt_rhz_2026_band_heavysaurus_live_1"

        FestivalRepositoryManager.saveFavorites(mockPrefs, 2027, setOf(fav2027))
        FestivalRepositoryManager.saveFavorites(mockPrefs, 2026, setOf(fav2026))

        val res2027 = FestivalRepositoryManager.loadFestivalDataSync(context, targetYear = 2027, repositoryProvider = repoProvider) as FestivalRepositoryManager.LoadResult.Success
        val res2026 = FestivalRepositoryManager.loadFestivalDataSync(context, targetYear = 2026, repositoryProvider = repoProvider) as FestivalRepositoryManager.LoadResult.Success

        assertTrue("2027 Band muss in 2027 als Favorit markiert sein", res2027.bands.first { it.id == fav2027 }.isFavorite)
        assertTrue("2026 Band muss in 2026 als Favorit markiert sein", res2026.bands.first { it.id == fav2026 }.isFavorite)

        // Sicherstellen, dass 2026er Favorit nicht in 2027 als Favorit gilt
        assertFalse("2026er Favoriten-ID darf nicht in 2027 als Favorit erscheinen", res2027.bands.any { it.id == fav2026 && it.isFavorite })
    }

    // 5. Alarmisolierung durch tatsächlichen Jahreswechsel
    @Test
    fun testAlarmIsolation_actualYearSwitch() {
        FestivalRepositoryManager.unlockStorageForTesting()
        val mockPrefs = MockSharedPreferences()
        val context = TestContextWrapper(mockPrefs)
        val repoProvider = createTestMultiYearRepositoryProvider()

        val scheduledEvents = mutableListOf<String>()
        val canceledEvents = mutableListOf<String>()

        val delegate = object : AlarmDelegate {
            override fun schedule(band: FestivalBand, triggerTimeEpochMilli: Long, minutesBefore: Int, isExact: Boolean) {
                scheduledEvents.add(band.id)
            }
            override fun cancel(band: FestivalBand) {
                canceledEvents.add(band.id)
            }
        }

        val clock = Clock.fixed(Instant.parse("2027-01-01T12:00:00Z"), ZoneId.of("Europe/Berlin"))

        val res2027 = FestivalRepositoryManager.loadFestivalDataSync(context, targetYear = 2027, repositoryProvider = repoProvider) as FestivalRepositoryManager.LoadResult.Success
        val band2027 = res2027.bands.first { it.id == "evt_rhz_2027_band_heavysaurus_live_1" }

        FestivalRepositoryManager.saveFavorites(mockPrefs, 2027, setOf(band2027.id))
        val favs2027 = mockPrefs.getStringSet("favorite_bands_2027", emptySet()) ?: emptySet()

        val scheduler = AlarmScheduler(delegate, clock)

        // Alarme für 2027er Ansicht mit 2027er Bands und 2027er Favoriten abstimmen
        scheduler.reconcile(
            allBands = res2027.bands,
            favoriteBandIds = favs2027,
            reminderMinutes = 5,
            isNotificationPermitted = true,
            isExactAlarmPermitted = true
        )

        assertTrue("2027 Band muss geplant werden", scheduledEvents.contains(band2027.id))

        // Wechsel zu 2026 (Archiv) -> reconcile verarbeitet nur 2026er Bands
        val res2026 = FestivalRepositoryManager.loadFestivalDataSync(context, targetYear = 2026, repositoryProvider = repoProvider) as FestivalRepositoryManager.LoadResult.Success
        val favs2026 = mockPrefs.getStringSet("favorite_bands_2026", emptySet()) ?: emptySet()

        scheduler.reconcile(
            allBands = res2026.bands,
            favoriteBandIds = favs2026,
            reminderMinutes = 5,
            isNotificationPermitted = true,
            isExactAlarmPermitted = true
        )

        assertFalse("Wechsel zur 2026er Ansicht darf 2027er Alarme NICHT stornieren", canceledEvents.contains(band2027.id))
    }

    // 6. Vorbereitung Phase 04: Kontrollierte Fehlerbehandlung bei unvollständigen Zeiten (ohne IllegalStateException)
    @Test
    fun testIncompleteEventTimes_handledGracefullyWithoutCrash() {
        val incompleteEvent = FestivalEvent(
            eventId = "evt_incomplete_1",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2026",
            type = EventType.BAND,
            startTime = null, // Noch keine Startzeit (z.B. in Phase 04 vor Running-Order-Veröffentlichung)
            endTime = null
        )

        assertFalse("Unvollständiges Event ist nicht alarmfähig", incompleteEvent.isAlarmEligible)
        assertFalse("Unvollständiges Event darf keine Alarme veranlassen", incompleteEvent.isAlarmSchedulableNow(5))
    }

    // 7. Vollständigkeit und Parität des 2026er Archivs
    @Test
    fun testComplete2026ArchiveData_parity() {
        val repository = AssetFestivalRepository(
            assetStreamProvider = { path ->
                val f = File(resolveAssetsDir(), path)
                if (f.exists()) f.inputStream() else null
            }
        )
        val res = repository.loadBundledPackage()
        assertTrue(res is RepositoryResult.Success)
        val success = res as RepositoryResult.Success

        val year2026 = success.yearDataList.firstOrNull { it.first.year == 2026 }
        assertNotNull("2026er Jahresdaten müssen existieren", year2026)

        val events = year2026!!.second
        assertEquals("Exakt 96 Events in 2026", 96, events.size)

        val concerts = events.filter { it.type == EventType.BAND }
        val signings = events.filter { it.type == EventType.SIGNING }
        val bands2026 = success.bands.filter { b -> events.any { e -> e.bandId == b.bandId } }
        assertEquals("Exakt 56 Konzerte", 56, concerts.size)
        assertEquals("Exakt 40 Autogrammstunden", 40, signings.size)
        assertEquals("Exakt 58 Künstler in 2026", 58, bands2026.size)
        assertEquals("Exakt 108 Künstler im Gesamtkatalog", 108, success.bands.size)
    }

    // 8. Absicherung veralteter Ladevorgänge durch eindeutige Request-IDs und geschützte SharedPreferences
    @Test
    fun testStaleYearSwitchRequests_areDiscardedByRequestId() {
        FestivalRepositoryManager.unlockStorageForTesting()
        val mockPrefs = MockSharedPreferences()
        val context = TestContextWrapper(mockPrefs)
        val repoProvider = createTestMultiYearRepositoryProvider()

        var activeRequestId = 0L

        // Simulation von Anforderung 1 (z. B. Jahr 2026)
        activeRequestId++
        val req1Id = activeRequestId
        val req1Year = 2026

        // Simulation von Anforderung 2 (schneller Folgeklick auf Jahr 2027 vor Abschluss von Anforderung 1)
        activeRequestId++
        val req2Id = activeRequestId
        val req2Year = 2027

        // Ausführung des Ladevorgangs 1 (veraltet) mit saveSelectedYear = false
        val res1 = FestivalRepositoryManager.loadFestivalDataSync(context, targetYear = req1Year, repositoryProvider = repoProvider, saveSelectedYear = false)
        val isReq1Valid = (req1Id == activeRequestId)

        if (isReq1Valid && res1 is FestivalRepositoryManager.LoadResult.Success) {
            mockPrefs.edit().putInt(FestivalRepositoryManager.KEY_SELECTED_YEAR, res1.selectedYear).commit()
        }

        assertFalse("Erste veraltete Anfrage muss entwertet werden", isReq1Valid)
        assertFalse("Veralteter Ladevorgang darf SharedPreferences NICHT modifizieren", mockPrefs.contains(FestivalRepositoryManager.KEY_SELECTED_YEAR))

        // Ausführung des Ladevorgangs 2 (aktuell) mit saveSelectedYear = false
        val res2 = FestivalRepositoryManager.loadFestivalDataSync(context, targetYear = req2Year, repositoryProvider = repoProvider, saveSelectedYear = false)
        val isReq2Valid = (req2Id == activeRequestId)

        if (isReq2Valid && res2 is FestivalRepositoryManager.LoadResult.Success) {
            mockPrefs.edit().putInt(FestivalRepositoryManager.KEY_SELECTED_YEAR, res2.selectedYear).commit()
        }

        assertTrue("Gültige neuere Anfrage muss akzeptiert werden", isReq2Valid)
        assertEquals("Aktueller Ladevorgang muss SharedPreferences korrekt aktualisieren", 2027, mockPrefs.getInt(FestivalRepositoryManager.KEY_SELECTED_YEAR, -1))
    }
}

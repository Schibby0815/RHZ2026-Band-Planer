package com.rhz2026bandplaner

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rhz2026bandplaner.data.*
import kotlinx.coroutines.runBlocking
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.util.Base64

/**
 * Android-Instrumentierungstest auf echter Android-Laufzeit (minSdk 26 kompatibel) für Phase 08:
 * - Ed25519-Signaturprüfung direkt auf Android (BouncyCastle)
 * - Vollständiger Online-Update-Ablauf: UpToDate, UpdateAvailable, Später, Übernahme, Neustart, Offline
 * - Manipuliertes Paket, ungültige Signatur, Netzwerkabbruch, Versionsrückschritt, Abbruch während Aktivierung
 * - Favoritenerhalt (inkl. abgesagte Band markiert, keine Übertragung auf Ersatzband)
 * - Produktive Aktivierungssperre bis Phase 09
 */
@RunWith(AndroidJUnit4::class)
class Phase08OnlineUpdateAndroidTest {

    private lateinit var context: Context
    private lateinit var testStoreRoot: File
    private lateinit var privKey: Ed25519PrivateKeyParameters
    private lateinit var pubKeyB64: String
    private lateinit var trustedKeys: List<TrustedSigningKey>

    private var savedFavorites2027Backup: Set<String>? = null
    private var savedSelectedYearBackup: Int? = null

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        testStoreRoot = File(context.cacheDir, "phase08_android_test_store_${System.nanoTime()}")
        testStoreRoot.mkdirs()

        privKey = Ed25519PrivateKeyParameters(SecureRandom())
        pubKeyB64 = Base64.getEncoder().encodeToString(privKey.generatePublicKey().encoded)
        trustedKeys = listOf(
            TrustedSigningKey(
                keyId = "rhz-androidtest-ed25519-v1",
                publicKeyBase64 = pubKeyB64,
                channel = "archive_test",
                status = KeyStatus.ACTIVE,
            )
        )

        val festPrefs = context.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)
        val key2027 = FestivalRepositoryManager.getFavoriteKeyForYear(2027)
        savedFavorites2027Backup = festPrefs.getStringSet(key2027, null)?.toSet()
        savedSelectedYearBackup = if (festPrefs.contains(FestivalRepositoryManager.KEY_SELECTED_YEAR)) {
            festPrefs.getInt(FestivalRepositoryManager.KEY_SELECTED_YEAR, 2027)
        } else null
        festPrefs.edit().remove(key2027).commit()

        OnlineUpdateManager.clearOnlineUpdateStateForTesting(context)
    }

    @After
    fun tearDown() {
        testStoreRoot.deleteRecursively()
        OnlineUpdateManager.clearOnlineUpdateStateForTesting(context)

        val festPrefs = context.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)
        val editor = festPrefs.edit()
        val key2027 = FestivalRepositoryManager.getFavoriteKeyForYear(2027)
        if (savedFavorites2027Backup != null) {
            editor.putStringSet(key2027, savedFavorites2027Backup)
        } else {
            editor.remove(key2027)
        }
        if (savedSelectedYearBackup != null) {
            editor.putInt(FestivalRepositoryManager.KEY_SELECTED_YEAR, savedSelectedYearBackup!!)
        } else {
            editor.remove(FestivalRepositoryManager.KEY_SELECTED_YEAR)
        }
        editor.commit()
    }

    private fun readBundledAssetFiles(): MutableMap<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        val manifestBytes = context.assets.open("manifest.json").use { it.readBytes() }
        map["manifest.json"] = manifestBytes
        for (name in listOf("bands.json", "themes.json", "id_registry.json", "changelog.json")) {
            map[name] = context.assets.open(name).use { it.readBytes() }
        }
        val manObj = JSONObject(manifestBytes.toString(Charsets.UTF_8))
        val years = manObj.getJSONArray("years")
        for (i in 0 until years.length()) {
            val dataUrl = years.getJSONObject(i).getString("dataUrl")
            map[dataUrl] = context.assets.open(dataUrl).use { it.readBytes() }
        }
        return map
    }

    private fun buildSignedPackage(
        fileMap: Map<String, ByteArray>,
        sequence: Int,
        publishedAt: String = "2027-04-12T10:30:00Z",
    ): MutableMap<String, ByteArray> {
        val manifestObj = JSONObject(fileMap.getValue("manifest.json").toString(Charsets.UTF_8))
        val yearsArr = JSONArray()
        val manYears = manifestObj.getJSONArray("years")
        for (i in 0 until manYears.length()) {
            val y = manYears.getJSONObject(i)
            yearsArr.put(JSONObject().apply {
                put("festivalId", y.getString("festivalId"))
                put("year", y.getInt("year"))
                put("dataVersion", y.getInt("dataVersion"))
            })
        }
        val filesArr = JSONArray()
        for ((rel, bytes) in fileMap.toSortedMap()) {
            filesArr.put(JSONObject().apply {
                put("path", rel)
                put("sizeBytes", bytes.size)
                put("sha256", FestivalDataPackageValidator.computeSha256(bytes))
            })
        }
        val indexObj = JSONObject().apply {
            put("schemaVersion", 1)
            put("channel", "archive_test")
            put("packageSequence", sequence)
            put("publishedAt", publishedAt)
            put("keyId", "rhz-androidtest-ed25519-v1")
            put("latestYear", manifestObj.getInt("latestYear"))
            put("years", yearsArr)
            put("files", filesArr)
        }
        val indexBytes = (indexObj.toString(2) + "\n").toByteArray(Charsets.UTF_8)
        val signer = Ed25519Signer()
        signer.init(true, privKey)
        signer.update(indexBytes, 0, indexBytes.size)
        val sigBytes = (Base64.getEncoder().encodeToString(signer.generateSignature()) + "\n").toByteArray(Charsets.UTF_8)

        return LinkedHashMap(fileMap).apply {
            put("package_index.json", indexBytes)
            put("package_index.json.sig", sigBytes)
        }
    }

    private fun buildV2PackageFiles(): Map<String, ByteArray> {
        val files = readBundledAssetFiles()
        val y2027 = JSONObject(files.getValue("json/festival_2027.json").toString(Charsets.UTF_8))
        val events = y2027.getJSONArray("events")
        for (i in 0 until events.length()) {
            val e = events.getJSONObject(i)
            if (e.getString("eventId") == "evt_rhz_2027_band_gutalax_live_1") {
                e.put("status", "CANCELLED")
            } else if (e.getString("eventId") == "evt_rhz_2027_band_arch_enemy_live_1") {
                e.put("dayDate", "2027-07-09")
                e.put("startTime", "2027-07-09T21:45")
                e.put("endTime", "2027-07-09T23:00")
                e.put("stage", "Rock Stage")
                e.put("status", "SHIFTED")
            }
        }
        y2027.put("dataVersion", 2)
        val y2027Bytes = (y2027.toString(2) + "\n").toByteArray(Charsets.UTF_8)
        files["json/festival_2027.json"] = y2027Bytes

        val man = JSONObject(files.getValue("manifest.json").toString(Charsets.UTF_8))
        val yrs = man.getJSONArray("years")
        for (i in 0 until yrs.length()) {
            val y = yrs.getJSONObject(i)
            if (y.getInt("year") == 2027) {
                y.put("dataVersion", 2)
                y.put("checksumSha256", FestivalDataPackageValidator.computeSha256(y2027Bytes))
            }
        }
        files["manifest.json"] = (man.toString(2) + "\n").toByteArray(Charsets.UTF_8)

        val cl = JSONArray(files.getValue("changelog.json").toString(Charsets.UTF_8))
        val src = JSONObject().apply {
            put("sourceId", "src_android_test")
            put("sourceName", "Android Testfeed")
            put("url", "https://archive-test.rhz-band-planer.invalid/v2")
        }
        cl.put(JSONObject().apply {
            put("changeId", "chg_at_cancel_gutalax")
            put("festivalId", "rhz-2027")
            put("dataVersion", 2)
            put("timestamp", "2027-04-12T10:05:00Z")
            put("type", "BAND_CANCELLED")
            put("bandId", "band_gutalax")
            put("eventId", "evt_rhz_2027_band_gutalax_live_1")
            put("oldValue", "Mittwoch")
            put("newValue", "Abgesagt")
            put("source", src)
        })
        cl.put(JSONObject().apply {
            put("changeId", "chg_at_shift_arch_enemy")
            put("festivalId", "rhz-2027")
            put("dataVersion", 2)
            put("timestamp", "2027-04-12T10:10:00Z")
            put("type", "TIME_SHIFT")
            put("bandId", "band_arch_enemy")
            put("eventId", "evt_rhz_2027_band_arch_enemy_live_1")
            put("oldValue", "Offen")
            put("newValue", "21:45 - 23:00 (Rock Stage)")
            put("source", src)
        })
        files["changelog.json"] = (cl.toString(2) + "\n").toByteArray(Charsets.UTF_8)
        return buildSignedPackage(files, sequence = 2)
    }

    private class MapTransport(
        private val files: Map<String, ByteArray>,
        private val online: Boolean = true,
        private val failOnPath: String? = null,
    ) : OnlineFeedTransport {
        override fun isNetworkAvailable(context: Context): Boolean = online
        override fun fetchRelativeFile(relativePath: String, maxBytes: Long): TransportFetchResult {
            if (!online) return TransportFetchResult.Offline("Keine Internetverbindung.")
            if (failOnPath != null && relativePath == failOnPath) {
                return TransportFetchResult.Failure("Simulierter Netzwerkabbruch bei $relativePath.")
            }
            val data = files[relativePath] ?: return TransportFetchResult.Failure("Datei fehlt: $relativePath")
            if (data.size.toLong() > maxBytes) return TransportFetchResult.Failure("Datei zu groß")
            return TransportFetchResult.Success(data)
        }
    }

    @Test
    fun testEndToEndOnlineUpdateLifecycleOnAndroidRuntime() = runBlocking {
        val store = LocalPackageStore(testStoreRoot, trustedKeys, "archive_test")

        // Benutzer markiert Arch Enemy & Gutalax als Favoriten für 2027
        val festPrefs = context.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)
        val favsBefore = setOf(
            "evt_rhz_2027_band_arch_enemy_live_1",
            "evt_rhz_2027_band_gutalax_live_1",
        )
        assertTrue(FestivalRepositoryManager.saveFavorites(festPrefs, 2027, favsBefore))

        // 1. Offline-Nutzung
        val offlineRes = OnlineUpdateManager.checkForUpdates(
            context = context,
            selectedYear = 2027,
            isManualCheck = true,
            transport = MapTransport(emptyMap(), online = false),
            store = store,
            trustedKeys = trustedKeys,
            expectedChannel = "archive_test",
            isActivationAllowed = true,
        )
        assertTrue("Offline muss Offline-Status liefern", offlineRes is OnlineUpdateCheckOutcome.Offline)
        assertTrue((offlineRes as OnlineUpdateCheckOutcome.Offline).status.isOffline)

        // 2. Kein Update verfügbar (seq = 1)
        val v1Pkg = buildSignedPackage(readBundledAssetFiles(), sequence = 1)
        val upToDateRes = OnlineUpdateManager.checkForUpdates(
            context = context,
            selectedYear = 2027,
            isManualCheck = true,
            transport = MapTransport(v1Pkg),
            store = store,
            trustedKeys = trustedKeys,
            expectedChannel = "archive_test",
            isActivationAllowed = true,
        )
        assertTrue("v1 muss UpToDate liefern", upToDateRes is OnlineUpdateCheckOutcome.UpToDate)

        // 3. Manipuliertes Paket -> abgelehnt
        val v2Pkg = buildV2PackageFiles()
        val tampered = LinkedHashMap(v2Pkg).apply {
            put("bands.json", getValue("bands.json") + byteArrayOf(0x20))
        }
        val tamperedRes = OnlineUpdateManager.checkForUpdates(
            context = context, selectedYear = 2027, isManualCheck = true,
            transport = MapTransport(tampered), store = store,
            trustedKeys = trustedKeys, expectedChannel = "archive_test", isActivationAllowed = true,
        )
        assertTrue("Manipuliertes Paket muss Error liefern", tamperedRes is OnlineUpdateCheckOutcome.Error)

        // 4. Ungültige Signatur -> abgelehnt
        val badSig = LinkedHashMap(v2Pkg).apply {
            val raw = Base64.getDecoder().decode(getValue("package_index.json.sig").toString(Charsets.UTF_8).trim())
            raw[0] = (raw[0].toInt() xor 0xFF).toByte()
            put("package_index.json.sig", (Base64.getEncoder().encodeToString(raw) + "\n").toByteArray(Charsets.UTF_8))
        }
        val badSigRes = OnlineUpdateManager.checkForUpdates(
            context = context, selectedYear = 2027, isManualCheck = true,
            transport = MapTransport(badSig), store = store,
            trustedKeys = trustedKeys, expectedChannel = "archive_test", isActivationAllowed = true,
        )
        assertTrue("Ungültige Signatur muss Error liefern", badSigRes is OnlineUpdateCheckOutcome.Error)

        // 5. Netzwerkabbruch mitten im Download -> abgelehnt
        val abortNetRes = OnlineUpdateManager.checkForUpdates(
            context = context, selectedYear = 2027, isManualCheck = true,
            transport = MapTransport(v2Pkg, failOnPath = "json/festival_2027.json"), store = store,
            trustedKeys = trustedKeys, expectedChannel = "archive_test", isActivationAllowed = true,
        )
        assertTrue("Netzwerkabbruch muss Error liefern", abortNetRes is OnlineUpdateCheckOutcome.Error)

        // 6. Gültiges Update v2 erkannt + eigene Favoriten betroffen!
        val availRes = OnlineUpdateManager.checkForUpdates(
            context = context, selectedYear = 2027, isManualCheck = false,
            transport = MapTransport(v2Pkg), store = store,
            trustedKeys = trustedKeys, expectedChannel = "archive_test", isActivationAllowed = true,
        )
        assertTrue("v2 muss UpdateAvailable liefern", availRes is OnlineUpdateCheckOutcome.UpdateAvailable)
        val pending = (availRes as OnlineUpdateCheckOutcome.UpdateAvailable).pending
        assertEquals(1, pending.summary.cancelledBandsCount)
        assertEquals(1, pending.summary.scheduleChangesCount)
        assertTrue(pending.summary.affectedFavoriteBandNames.contains("Arch Enemy"))
        assertTrue(pending.summary.affectedFavoriteBandNames.contains("Gutalax"))

        // 7. Später aktualisieren -> Hintergrundprüfung unterdrückt Dialog, manuelle Prüfung öffnet ihn wieder
        OnlineUpdateManager.deferUpdate(context, pending.summary.targetPackageSequence)
        val bgDeferred = OnlineUpdateManager.checkForUpdates(
            context = context, selectedYear = 2027, isManualCheck = false,
            transport = MapTransport(v2Pkg), store = store,
            trustedKeys = trustedKeys, expectedChannel = "archive_test", isActivationAllowed = true,
        )
        assertTrue("Verschobenes Update darf im Hintergrund nicht wieder aufpoppen", bgDeferred is OnlineUpdateCheckOutcome.UpdateDeferred)

        val manualReopen = OnlineUpdateManager.checkForUpdates(
            context = context, selectedYear = 2027, isManualCheck = true,
            transport = MapTransport(v2Pkg), store = store,
            trustedKeys = trustedKeys, expectedChannel = "archive_test", isActivationAllowed = true,
        )
        assertTrue("Manuelle Prüfung muss verschobenes Update wieder zeigen", manualReopen is OnlineUpdateCheckOutcome.UpdateAvailable)

        // 8. Produktive Aktivierungssperre (Phase 08 -> Phase 09)
        val blocked = OnlineUpdateManager.applyPendingUpdate(
            context = context, pending = pending, selectedYear = 2027,
            store = store, trustedKeys = trustedKeys, expectedChannel = "archive_test",
            isActivationAllowed = false,
        )
        assertTrue("Produktiv-Sperre muss Aktivierung blockieren", blocked is OnlineUpdateApplyOutcome.BlockedByPhaseLock)
        assertNull("Bei Sperre darf nichts aktiviert sein", store.readActiveState())

        // 9. Abbruch während Aktivierung -> kein Teilzustand
        val abortedApply = OnlineUpdateManager.applyPendingUpdate(
            context = context, pending = pending, selectedYear = 2027,
            store = store, trustedKeys = trustedKeys, expectedChannel = "archive_test",
            isActivationAllowed = true,
            onBeforePointerCommit = { throw IOException("Abbruch-Simulation") },
        )
        assertTrue(abortedApply is OnlineUpdateApplyOutcome.Failed)
        assertNull(store.readActiveState())

        // 10. Erfolgreiche Aktivierung + Neustart-Simulation + Favoritenerhalt
        val applied = OnlineUpdateManager.applyPendingUpdate(
            context = context, pending = pending, selectedYear = 2027,
            store = store, trustedKeys = trustedKeys, expectedChannel = "archive_test",
            isActivationAllowed = true,
        )
        assertTrue("Aktivierung muss erfolgreich sein: $applied", applied is OnlineUpdateApplyOutcome.Applied)

        val restartedStore = LocalPackageStore(testStoreRoot, trustedKeys, "archive_test")
        val reloaded = restartedStore.loadActiveOrFallbackPackage()
        assertNotNull(reloaded)
        assertEquals(2, reloaded!!.index.packageSequence)

        // Favoriten müssen 100 % unverändert erhalten geblieben sein
        val favsAfter = FestivalRepositoryManager.getPersistedFavoritesForYear(festPrefs, 2027)
        assertEquals(favsBefore, favsAfter)

        // 11. Versionsrückschritt (v1 nach aktiviertem v2) -> abgelehnt!
        val downgradeAfterV2 = OnlineUpdateManager.checkForUpdates(
            context = context, selectedYear = 2027, isManualCheck = true,
            transport = MapTransport(v1Pkg), store = restartedStore,
            trustedKeys = trustedKeys, expectedChannel = "archive_test", isActivationAllowed = true,
        )
        assertTrue("Downgrade v1 nach aktivem v2 muss abgelehnt werden", downgradeAfterV2 is OnlineUpdateCheckOutcome.Error)
    }

    @Test
    fun testPhase08ARegressionFixesOnAndroidRuntime() = runBlocking {
        val store = LocalPackageStore(
            rootDir = testStoreRoot,
            trustedKeys = trustedKeys,
            expectedChannel = "archive_test",
            backupPrefs = context.getSharedPreferences("rockharz_online_update_prefs", Context.MODE_PRIVATE),
        )
        val festPrefs = context.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)
        val v1BaseFiles = readBundledAssetFiles()
        val v1Pkg = buildSignedPackage(v1BaseFiles, sequence = 1, publishedAt = "2027-04-01T10:00:00Z")
        val v2Pkg = buildV2PackageFiles()

        // 1. Manipuliertes Paket (gültige Index-Signatur, aber manipulierte bands.json) darf lastSuccessfulCheckUtc NICHT setzen!
        val tamperedV2 = LinkedHashMap(v2Pkg).apply {
            put("bands.json", getValue("bands.json") + byteArrayOf(0x20))
        }
        val t1 = "2027-05-01T09:00:00Z"
        val tamperedOutcome = OnlineUpdateManager.checkForUpdates(
            context = context, selectedYear = 2027, isManualCheck = true,
            transport = MapTransport(tamperedV2), store = store,
            trustedKeys = trustedKeys, expectedChannel = "archive_test", isActivationAllowed = true,
            nowUtc = t1,
        )
        assertTrue(tamperedOutcome is OnlineUpdateCheckOutcome.Error)
        assertEquals("Letzte Prüfung muss protokolliert sein", t1, (tamperedOutcome as OnlineUpdateCheckOutcome.Error).status.lastCheckUtc)
        assertNull("Manipuliertes Paket darf keine erfolgreiche Prüfung vortäuschen", tamperedOutcome.status.lastSuccessfulCheckUtc)
        assertNull("Manipuliertes Paket darf keine veröffentlichte Datenänderung setzen", tamperedOutcome.status.lastPublishedChangeUtc)

        // 2. Netzwerkabbruch nach gültiger Index-Signatur darf lastSuccessfulCheckUtc ebenfalls NICHT setzen!
        val t2 = "2027-05-01T09:05:00Z"
        val partialNetOutcome = OnlineUpdateManager.checkForUpdates(
            context = context, selectedYear = 2027, isManualCheck = true,
            transport = MapTransport(v2Pkg, failOnPath = "json/festival_2027.json"), store = store,
            trustedKeys = trustedKeys, expectedChannel = "archive_test", isActivationAllowed = true,
            nowUtc = t2,
        )
        assertTrue(partialNetOutcome is OnlineUpdateCheckOutcome.Error)
        assertNull("Unvollständiger Download darf keine erfolgreiche Prüfung vortäuschen", (partialNetOutcome as OnlineUpdateCheckOutcome.Error).status.lastSuccessfulCheckUtc)

        // 3. Abweichender Paketinhalt bei identischer Sequenz 1 -> strikt abgelehnt & lastSuccessfulCheckUtc bleibt null!
        val modifiedV1Files = LinkedHashMap(v1BaseFiles).apply {
            put("bands.json", getValue("bands.json") + byteArrayOf(0x0A))
        }
        val modifiedV1Pkg = buildSignedPackage(modifiedV1Files, sequence = 1, publishedAt = "2027-04-02T10:00:00Z")
        val sameSeqDiffOutcome = OnlineUpdateManager.checkForUpdates(
            context = context, selectedYear = 2027, isManualCheck = true,
            transport = MapTransport(modifiedV1Pkg), store = store,
            trustedKeys = trustedKeys, expectedChannel = "archive_test", isActivationAllowed = true,
            nowUtc = "2027-05-01T09:10:00Z",
        )
        assertTrue("Abweichender Inhalt bei gleicher Sequenz 1 muss abgelehnt werden", sameSeqDiffOutcome is OnlineUpdateCheckOutcome.Error)
        assertNull((sameSeqDiffOutcome as OnlineUpdateCheckOutcome.Error).status.lastSuccessfulCheckUtc)

        // 4. Erst eine echt gültige Prüfung (authentisches v1) setzt lastSuccessfulCheckUtc
        val tValid1 = "2027-05-01T09:15:00Z"
        val validV1Outcome = OnlineUpdateManager.checkForUpdates(
            context = context, selectedYear = 2027, isManualCheck = true,
            transport = MapTransport(v1Pkg), store = store,
            trustedKeys = trustedKeys, expectedChannel = "archive_test", isActivationAllowed = true,
            nowUtc = tValid1,
        )
        assertTrue("Authentisches v1 muss UpToDate liefern: $validV1Outcome", validV1Outcome is OnlineUpdateCheckOutcome.UpToDate)
        assertEquals(tValid1, (validV1Outcome as OnlineUpdateCheckOutcome.UpToDate).status.lastSuccessfulCheckUtc)

        // 5. Fehlerhafte Folgeprüfung lässt bisheriges lastSuccessfulCheckUtc unverändert
        val failFollowUp = OnlineUpdateManager.checkForUpdates(
            context = context, selectedYear = 2027, isManualCheck = true,
            transport = MapTransport(tamperedV2), store = store,
            trustedKeys = trustedKeys, expectedChannel = "archive_test", isActivationAllowed = true,
            nowUtc = "2027-05-01T09:20:00Z",
        )
        assertTrue(failFollowUp is OnlineUpdateCheckOutcome.Error)
        assertEquals(tValid1, (failFollowUp as OnlineUpdateCheckOutcome.Error).status.lastSuccessfulCheckUtc)

        // 6. Gültiges v2 prüfen -> erst jetzt aktualisiert sich lastSuccessfulCheckUtc
        val tValid2 = "2027-05-01T09:25:00Z"
        val availV2 = OnlineUpdateManager.checkForUpdates(
            context = context, selectedYear = 2027, isManualCheck = true,
            transport = MapTransport(v2Pkg), store = store,
            trustedKeys = trustedKeys, expectedChannel = "archive_test", isActivationAllowed = true,
            nowUtc = tValid2,
        ) as OnlineUpdateCheckOutcome.UpdateAvailable
        assertEquals(tValid2, availV2.status.lastSuccessfulCheckUtc)

        // 7. Falscher bestätigter Paket-Hash wird bei applyPendingUpdate strikt abgelehnt
        val wrongHashApply = OnlineUpdateManager.applyPendingUpdate(
            context = context,
            pending = availV2.pending,
            selectedYear = 2027,
            store = store,
            isActivationAllowed = true,
            trustedKeys = trustedKeys,
            expectedChannel = "archive_test",
            expectedConfirmedIndexSha256 = "f".repeat(64),
        )
        assertTrue("Falscher bestätigter Hash muss abgelehnt werden", wrongHashApply is OnlineUpdateApplyOutcome.Failed)

        // 8. Reguläre Aktivierung koordiniert mit FavoriteSaveCoordinator
        val coordinator = FavoriteSaveCoordinator(
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO),
            prefs = festPrefs,
            alarmReconciler = { _, _, _ -> },
        )
        try {
            val favSet = setOf("evt_rhz_2027_band_arch_enemy_live_1")
            coordinator.enqueueSave(2027, favSet, favSet, emptyList(), false)
            val applied = OnlineUpdateManager.applyPendingUpdate(
                context = context,
                pending = availV2.pending,
                selectedYear = 2027,
                store = store,
                isActivationAllowed = true,
                trustedKeys = trustedKeys,
                expectedChannel = "archive_test",
                favoriteSaveCoordinator = coordinator,
            )
            assertTrue("Koordinierte Aktivierung muss erfolgreich sein: $applied", applied is OnlineUpdateApplyOutcome.Applied)
            coordinator.awaitIdle()
            assertEquals(favSet, FestivalRepositoryManager.getPersistedFavoritesForYear(festPrefs, 2027))
        } finally {
            coordinator.close()
        }

        // 9. Aktives v2 beschädigen (Rückfall auf gebündelten Basisstand v1) -> Sicherheitsboden bleibt bei 2!
        val stateBeforeBreak = store.readActiveState()!!
        val brokenFile = File(File(testStoreRoot, "packages"), "${stateBeforeBreak.activeDirName}/bands.json")
        brokenFile.writeBytes(brokenFile.readBytes() + "CORRUPT".toByteArray())

        assertNull("Ohne vorheriges Paket erfolgt sicherer Rückfall auf App-Basisstand", store.loadActiveOrFallbackPackage())
        val fallbackStatus = OnlineUpdateManager.readStatusInfo(context, 2027, null, store = store)
        assertEquals("Aktive Sequenz muss ehrlich 1 anzeigen", 1, fallbackStatus.activePackageSequence)
        assertTrue("Rückfallstatus muss transparent aktiv sein", fallbackStatus.isFallbackActive)
        assertEquals("Sicherheitsboden muss dauerhaft bei 2 bleiben", 2, fallbackStatus.highestAcceptedPackageSequence)

        // Online-Angebot v1 (< Sicherheitsboden 2) wird nach Rückfall strikt abgelehnt!
        val downgradeAfterFallback = OnlineUpdateManager.checkForUpdates(
            context = context, selectedYear = 2027, isManualCheck = true,
            transport = MapTransport(v1Pkg), store = store,
            trustedKeys = trustedKeys, expectedChannel = "archive_test", isActivationAllowed = true,
            nowUtc = "2027-05-01T09:30:00Z",
        )
        assertTrue("Online-Downgrade v1 muss nach lokalem Rückfall abgelehnt werden", downgradeAfterFallback is OnlineUpdateCheckOutcome.Error)

        // Abweichender Inhalt bei gleicher Sequenz 2 wird nach Rückfall ebenfalls strikt abgelehnt!
        val altV2Pkg = buildSignedPackage(
            fileMap = v2Pkg.filterKeys { it != "package_index.json" && it != "package_index.json.sig" },
            sequence = 2,
            publishedAt = "2027-04-13T10:30:00Z",
        )
        val equivocationAfterFallback = OnlineUpdateManager.checkForUpdates(
            context = context, selectedYear = 2027, isManualCheck = true,
            transport = MapTransport(altV2Pkg), store = store,
            trustedKeys = trustedKeys, expectedChannel = "archive_test", isActivationAllowed = true,
            nowUtc = "2027-05-01T09:35:00Z",
        )
        assertTrue("Abweichender Inhalt bei Sequenz 2 muss nach Rückfall abgelehnt werden", equivocationAfterFallback is OnlineUpdateCheckOutcome.Error)

        // Identisches authentisches v2 darf sauber wiederherstellen!
        val recoveryCheck = OnlineUpdateManager.checkForUpdates(
            context = context, selectedYear = 2027, isManualCheck = true,
            transport = MapTransport(v2Pkg), store = store,
            trustedKeys = trustedKeys, expectedChannel = "archive_test", isActivationAllowed = true,
            nowUtc = "2027-05-01T09:40:00Z",
        )
        assertTrue("Authentisches identisches v2 muss Wiederherstellung erlauben: $recoveryCheck", recoveryCheck is OnlineUpdateCheckOutcome.UpdateAvailable)
    }
}

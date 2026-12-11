package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.*
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.time.LocalDateTime
import java.util.Base64

/**
 * Umfassende Phase-08-Regressionstests für:
 * - RFC 8032 Ed25519-Signaturprüfung (minSdk-26-kompatibel über BouncyCastle)
 * - Signierten Paketindex, Manipulations-, Schlüsselrotations-, Downgrade- & Archivschutz
 * - Doppelte JSON-Schlüssel, ungültiges UTF-8, HTTPS-Endpunktschutz
 * - Atomaren lokalen Paketspeicher (Staging, Neustart, Rückfall, Abbruch während Aktivierung)
 * - Jahresbezogene Änderungshistorie ohne Duplikate
 * - Realistische signierte RHZ-Archiv-Test-Pakete & Build-Varianten-Trennung
 */
class Phase08OnlineUpdateAndHistoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.replace(" ", "")
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    private fun resolveProjectFile(relativeFromApp: String): File {
        val f1 = File(relativeFromApp)
        val f2 = File("app/$relativeFromApp")
        return if (f1.exists()) f1 else f2
    }

    private fun generateEd25519Keypair(): Pair<Ed25519PrivateKeyParameters, String> {
        val priv = Ed25519PrivateKeyParameters(SecureRandom())
        val pubB64 = Base64.getEncoder().encodeToString(priv.generatePublicKey().encoded)
        return Pair(priv, pubB64)
    }

    private fun signEd25519Base64(message: ByteArray, priv: Ed25519PrivateKeyParameters): String {
        val signer = Ed25519Signer()
        signer.init(true, priv)
        signer.update(message, 0, message.size)
        return Base64.getEncoder().encodeToString(signer.generateSignature()) + "\n"
    }

    private fun loadDirectoryBytes(dir: File): Map<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        dir.walkTopDown().filter { it.isFile }.forEach { f ->
            val rel = dir.toPath().relativize(f.toPath()).toString().replace("\\", "/")
            if (rel != "package_index.json" && rel != "package_index.json.sig") {
                map[rel] = f.readBytes()
            }
        }
        return map
    }

    private fun signFileMap(
        fileMap: Map<String, ByteArray>,
        priv: Ed25519PrivateKeyParameters,
        keyId: String,
        channel: String,
        sequence: Int,
        publishedAt: String = "2027-04-12T10:30:00Z",
    ): Triple<ByteArray, String, Map<String, ByteArray>> {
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
            put("channel", channel)
            put("packageSequence", sequence)
            put("publishedAt", publishedAt)
            put("keyId", keyId)
            put("latestYear", manifestObj.getInt("latestYear"))
            put("years", yearsArr)
            put("files", filesArr)
        }
        val indexBytes = (indexObj.toString(2) + "\n").toByteArray(Charsets.UTF_8)
        val sigText = signEd25519Base64(indexBytes, priv)
        return Triple(indexBytes, sigText, fileMap)
    }

    // 1. RFC 8032 offizieller Ed25519-Testvektor 1 (leere Nachricht) & 2 (1-Byte-Nachricht 0x72)
    @Test
    fun test01_ed25519_rfc8032OfficialTestVectors() {
        // RFC 8032 Section 7.1 TEST 1 (empty message)
        val pub1 = hexToBytes("d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a")
        val sig1 = hexToBytes(
            "e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e06522490155" +
                "5fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b"
        )
        assertTrue(Ed25519SignatureVerifier.verify(ByteArray(0), sig1, pub1))
        assertFalse(Ed25519SignatureVerifier.verify(byteArrayOf(0x00), sig1, pub1))

        val badSig = sig1.copyOf().also { it[0] = (it[0].toInt() xor 0x01).toByte() }
        assertFalse(Ed25519SignatureVerifier.verify(ByteArray(0), badSig, pub1))

        // RFC 8032 Section 7.1 TEST 2 (message = 0x72)
        val pub2 = hexToBytes("3d4017c3e843895a92b70aa74d1b7ebc9c982ccf2ec4968cc0cd55f12af4660c")
        val sig2 = hexToBytes(
            "92a009a9f0d4cab8720e820b5f642540a2b27b5416503f8fb3762223ebdb69da" +
                "085ac1e43e15996e458f3613d0f11d8c387b2eaeb4302aeeb00d291612bb0c00"
        )
        assertTrue(Ed25519SignatureVerifier.verify(byteArrayOf(0x72), sig2, pub2))
        assertFalse(Ed25519SignatureVerifier.verify(byteArrayOf(0x73), sig2, pub2))

        // Ungültige Schlüssellänge / Signaturlänge
        assertFalse(Ed25519SignatureVerifier.verify(byteArrayOf(0x72), ByteArray(32), pub2))
        assertFalse(Ed25519SignatureVerifier.verify(byteArrayOf(0x72), sig2, ByteArray(16)))
    }

    // 2. Alle generierten signierten RHZ-Archiv-Test-Pakete (v1, v2, v3, manipuliert, ungültige Signatur)
    @Test
    fun test02_archiveTestFeedPackages_verifyAndRejectCorrectly() {
        val feedRoot = resolveProjectFile("src/archiveTest/resources/online_test_feed")
        assertTrue("online_test_feed muss existieren", feedRoot.isDirectory)

        val testKeys = listOf(
            TrustedSigningKey(
                keyId = "rhz-archivetest-ed25519-v1",
                publicKeyBase64 = "iZN5/Xv+oaY8krX9GxbiIRHhHbl8w9UNSBSjU9WEV0M=",
                channel = "archive_test",
                status = KeyStatus.ACTIVE,
            ),
            TrustedSigningKey(
                keyId = "rhz-archivetest-ed25519-v2",
                publicKeyBase64 = "z75ewwarT8/SieRyiycRSs1OL4TEtjZ/Paxe4XjEIz0=",
                channel = "archive_test",
                status = KeyStatus.ACTIVE,
            ),
        )

        fun verifyScenario(name: String, minSeq: Int): VerifiedOnlinePackageResult {
            val dir = File(feedRoot, name)
            val idxBytes = File(dir, "package_index.json").readBytes()
            val sigText = File(dir, "package_index.json.sig").readText(Charsets.UTF_8)
            val files = loadDirectoryBytes(dir)
            return OnlinePackageVerifier.verifyCompletePackage(
                indexBytes = idxBytes,
                signatureText = sigText,
                fileBytesMap = files,
                trustedKeys = testKeys,
                expectedChannel = "archive_test",
                minPackageSequence = minSeq,
            )
        }

        val v1 = verifyScenario("v1_no_update", 1)
        assertTrue("v1_no_update muss valide sein: $v1", v1 is VerifiedOnlinePackageResult.Valid)

        val v2 = verifyScenario("v2_update_available", 2)
        assertTrue("v2_update_available muss valide sein: $v2", v2 is VerifiedOnlinePackageResult.Valid)
        val v2Valid = v2 as VerifiedOnlinePackageResult.Valid
        // Verify Gutalax is marked CANCELLED (not deleted) and Sodom replacement has null slot!
        val y2027Events = v2Valid.validatedPackage.yearDataList.first { it.first.year == 2027 }.second
        val gutalax = y2027Events.firstOrNull { it.bandId == "band_gutalax" }
        assertNotNull("Gutalax darf nicht gelöscht sein", gutalax)
        assertEquals(EventStatus.CANCELLED, gutalax!!.status)
        assertEquals("evt_rhz_2027_band_sodom_live_1", gutalax.replacedEventId)

        val sodom = y2027Events.firstOrNull { it.bandId == "band_sodom" }
        assertNotNull("Ersatzband Sodom muss vorhanden sein", sodom)
        assertEquals(EventStatus.ANNOUNCED, sodom!!.status)
        assertNull("Ersatzband darf keinen ungeprüften Tag erben", sodom.dayDate)
        assertNull("Ersatzband darf keine ungeprüfte Zeit erben", sodom.startTime)

        val v3 = verifyScenario("v3_key_rotation", 3)
        assertTrue("v3_key_rotation (Key v2) muss valide sein: $v3", v3 is VerifiedOnlinePackageResult.Valid)

        val tampered = verifyScenario("v2_tampered_file", 1)
        assertTrue("Manipuliertes Paket muss abgelehnt werden", tampered is VerifiedOnlinePackageResult.Invalid)

        val badSig = verifyScenario("v2_invalid_signature", 1)
        assertTrue("Ungültige Signatur muss abgelehnt werden", badSig is VerifiedOnlinePackageResult.Invalid)

        // Downgrade-Schutz: v1 darf nicht akzeptiert werden, wenn minPackageSequence = 2
        val downgrade = verifyScenario("v1_no_update", 2)
        assertTrue("Versionsrückschritt muss abgelehnt werden", downgrade is VerifiedOnlinePackageResult.Invalid)
    }

    // 3. Schlüsselwechsel (VERIFY_ONLY erlaubt, REVOKED & unbekannter Schlüssel abgelehnt)
    @Test
    fun test03_keyRotationAndRevocation() {
        val assetsDir = resolveProjectFile("src/main/assets")
        val files = loadDirectoryBytes(assetsDir)
        val (priv1, pub1) = generateEd25519Keypair()
        val (_, pub2) = generateEd25519Keypair()

        val (idxBytes, sigText, boundFiles) = signFileMap(
            fileMap = files,
            priv = priv1,
            keyId = "rhz-prod-ed25519-v1",
            channel = "production",
            sequence = 2,
        )

        val verifyOnlyKey = TrustedSigningKey("rhz-prod-ed25519-v1", pub1, "production", KeyStatus.VERIFY_ONLY)
        val activeNewKey = TrustedSigningKey("rhz-prod-ed25519-v2", pub2, "production", KeyStatus.ACTIVE)
        val revokedKey = TrustedSigningKey("rhz-prod-ed25519-v1", pub1, "production", KeyStatus.REVOKED)

        val resVerifyOnly = OnlinePackageVerifier.verifyCompletePackage(
            idxBytes, sigText, boundFiles, listOf(verifyOnlyKey, activeNewKey), "production", 2
        )
        assertTrue("VERIFY_ONLY Schlüssel muss Altpaket weiterhin verifizieren", resVerifyOnly is VerifiedOnlinePackageResult.Valid)

        val resRevoked = OnlinePackageVerifier.verifyCompletePackage(
            idxBytes, sigText, boundFiles, listOf(revokedKey, activeNewKey), "production", 2
        )
        assertTrue("Widerrufener Schlüssel (REVOKED) muss abgelehnt werden", resRevoked is VerifiedOnlinePackageResult.Invalid)

        val resUnknown = OnlinePackageVerifier.verifyCompletePackage(
            idxBytes, sigText, boundFiles, listOf(activeNewKey), "production", 2
        )
        assertTrue("Unbekannter Schlüssel muss abgelehnt werden", resUnknown is VerifiedOnlinePackageResult.Invalid)
    }

    // 4. Doppelte JSON-Schlüssel, ungültiges UTF-8 und Schutz historischer Archivdaten
    @Test
    fun test04_duplicateJsonKeysBadUtf8AndHistoricalArchiveProtection() {
        val assetsDir = resolveProjectFile("src/archiveTest/assets")
        val baseFiles = loadDirectoryBytes(assetsDir)
        val (priv, pub) = generateEd25519Keypair()
        val keys = listOf(TrustedSigningKey("rhz-test-k1", pub, "archive_test", KeyStatus.ACTIVE))

        // 4a: Doppelter JSON-Schlüssel in package_index.json -> abgelehnt
        val (idxBytes, sigText, _) = signFileMap(baseFiles, priv, "rhz-test-k1", "archive_test", 2)
        val dupIndexText = idxBytes.toString(Charsets.UTF_8)
            .replace("\"schemaVersion\": 1,", "\"schemaVersion\": 1,\n  \"schemaVersion\": 1,")
        val dupIndexBytes = dupIndexText.toByteArray(Charsets.UTF_8)
        val dupSig = signEd25519Base64(dupIndexBytes, priv)
        val dupRes = OnlinePackageVerifier.verifySignedIndex(dupIndexBytes, dupSig, keys, "archive_test", 1)
        assertTrue("Doppelter JSON-Schlüssel muss abgelehnt werden", dupRes is SignedIndexVerificationResult.Invalid)

        // 4b: Ungültiges UTF-8 in package_index.json -> abgelehnt
        val badUtf8 = byteArrayOf(0x7B, 0xFF.toByte(), 0xFE.toByte(), 0x7D)
        val badUtf8Res = OnlinePackageVerifier.verifySignedIndex(badUtf8, sigText, keys, "archive_test", 1)
        assertTrue("Fehlerhaftes UTF-8 muss abgelehnt werden", badUtf8Res is SignedIndexVerificationResult.Invalid)

        // 4c: Schutz historischer Archivdaten (Veränderung von festival_2025.json trotz gültiger Signatur -> abgelehnt!)
        val basePkgRes = OnlinePackageVerifier.verifyCompletePackage(idxBytes, sigText, baseFiles, keys, "archive_test", 1)
        val basePkg = (basePkgRes as VerifiedOnlinePackageResult.Valid).validatedPackage
        val baselineRepoSuccess = RepositoryResult.Success(
            manifest = basePkg.manifest,
            bands = basePkg.bands,
            yearDataList = basePkg.yearDataList,
            themes = basePkg.themes,
            changeLog = basePkg.changeLog,
            registry = basePkg.registry,
        )

        val mutatedFiles = LinkedHashMap(baseFiles)
        val y2025Text = mutatedFiles.getValue("json/festival_2025.json").toString(Charsets.UTF_8)
        val y2025Obj = JSONObject(y2025Text).apply { put("name", "ROCKHARZ 2025 MANIPULIERT") }
        val y2025Bytes = (y2025Obj.toString(2) + "\n").toByteArray(Charsets.UTF_8)
        mutatedFiles["json/festival_2025.json"] = y2025Bytes

        val manObj = JSONObject(mutatedFiles.getValue("manifest.json").toString(Charsets.UTF_8))
        val yrs = manObj.getJSONArray("years")
        for (i in 0 until yrs.length()) {
            val entry = yrs.getJSONObject(i)
            if (entry.getInt("year") == 2025) {
                entry.put("checksumSha256", FestivalDataPackageValidator.computeSha256(y2025Bytes))
            }
        }
        mutatedFiles["manifest.json"] = (manObj.toString(2) + "\n").toByteArray(Charsets.UTF_8)

        val (mutIdx, mutSig, _) = signFileMap(mutatedFiles, priv, "rhz-test-k1", "archive_test", 2)
        val archiveCheck = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = mutIdx,
            signatureText = mutSig,
            fileBytesMap = mutatedFiles,
            trustedKeys = keys,
            expectedChannel = "archive_test",
            minPackageSequence = 2,
            currentBaseline = baselineRepoSuccess,
        )
        assertTrue(
            "Veränderung historischer Archivdaten muss trotz gültiger Signatur abgelehnt werden!",
            archiveCheck is VerifiedOnlinePackageResult.Invalid
        )
    }

    // 5. HTTPS-Endpunkt-Whitelist, Weiterleitungs- & Pfadsicherheit
    @Test
    fun test05_safeHttpsUrlAllowlistAndPathGuards() {
        val allowed = setOf("https://schibby0815.github.io/RHZ2026-Band-Planer/data/")
        assertTrue(SafeOnlineHttpClient.isTrustedHttpsUrl("https://schibby0815.github.io/RHZ2026-Band-Planer/data/package_index.json", allowed))
        assertNotNull(SafeOnlineHttpClient.resolveSafeUrl(allowed.first(), "json/festival_2027.json", allowed))

        // HTTP, fremde Domains, Zugangsdaten, Path-Traversal strikt ablehnen
        assertFalse(SafeOnlineHttpClient.isTrustedHttpsUrl("http://schibby0815.github.io/RHZ2026-Band-Planer/data/package_index.json", allowed))
        assertFalse(SafeOnlineHttpClient.isTrustedHttpsUrl("https://evil.example.com/RHZ2026-Band-Planer/data/package_index.json", allowed))
        assertFalse(SafeOnlineHttpClient.isTrustedHttpsUrl("https://user:pass@schibby0815.github.io/RHZ2026-Band-Planer/data/package_index.json", allowed))
        assertNull(SafeOnlineHttpClient.resolveSafeUrl(allowed.first(), "../secret.json", allowed))
        assertNull(SafeOnlineHttpClient.resolveSafeUrl(allowed.first(), "/etc/passwd", allowed))
        assertNull(SafeOnlineHttpClient.resolveSafeUrl(allowed.first(), "json\\festival_2027.json", allowed))
    }

    // 6. Atomarer lokaler Paketspeicher: Staging, Neustart, Abbruch während Aktivierung & Rückfall auf letztes gültiges Paket
    @Test
    fun test06_localPackageStore_atomicActivationAbortAndFallback() {
        val feedRoot = resolveProjectFile("src/archiveTest/resources/online_test_feed")
        val testKeys = listOf(
            TrustedSigningKey("rhz-archivetest-ed25519-v1", "iZN5/Xv+oaY8krX9GxbiIRHhHbl8w9UNSBSjU9WEV0M=", "archive_test", KeyStatus.ACTIVE),
            TrustedSigningKey("rhz-archivetest-ed25519-v2", "z75ewwarT8/SieRyiycRSs1OL4TEtjZ/Paxe4XjEIz0=", "archive_test", KeyStatus.ACTIVE),
        )

        fun loadVerified(scenario: String, minSeq: Int): VerifiedOnlinePackageResult.Valid {
            val dir = File(feedRoot, scenario)
            val res = OnlinePackageVerifier.verifyCompletePackage(
                indexBytes = File(dir, "package_index.json").readBytes(),
                signatureText = File(dir, "package_index.json.sig").readText(Charsets.UTF_8),
                fileBytesMap = loadDirectoryBytes(dir),
                trustedKeys = testKeys,
                expectedChannel = "archive_test",
                minPackageSequence = minSeq,
            )
            return res as VerifiedOnlinePackageResult.Valid
        }

        val storeRoot = tempFolder.newFolder("online_store_test")
        val store = LocalPackageStore(storeRoot, testKeys, "archive_test")

        // Zunächst leer -> Rückfall auf gebündelte Assets (null)
        assertNull(store.loadActiveOrFallbackPackage())

        // Aktivierung v2
        val v2 = loadVerified("v2_update_available", 2)
        val act2 = store.stageAndActivate(v2, activatedAtUtc = "2027-04-12T11:00:00Z")
        assertTrue(act2 is LocalActivationResult.Activated)

        // Simulierter App-Neustart: neue LocalPackageStore-Instanz lädt v2 offline von Disk
        val storeAfterRestart = LocalPackageStore(storeRoot, testKeys, "archive_test")
        val loadedAfterRestart = storeAfterRestart.loadActiveOrFallbackPackage()
        assertNotNull(loadedAfterRestart)
        assertEquals(2, loadedAfterRestart!!.index.packageSequence)
        assertFalse(loadedAfterRestart.usedFallbackPackage)

        // Abbruch während Aktivierung von v3 -> aktiver Stand MUSS unverändert auf v2 bleiben!
        val v3 = loadVerified("v3_key_rotation", 3)
        val aborted = storeAfterRestart.stageAndActivate(
            verified = v3,
            activatedAtUtc = "2027-04-20T15:00:00Z",
            onBeforePointerCommit = { throw IOException("Simulierter Stromausfall vor Zeigerwechsel") },
        )
        assertTrue("Abbruch während Aktivierung muss Failed liefern", aborted is LocalActivationResult.Failed)
        val afterAbort = storeAfterRestart.loadActiveOrFallbackPackage()
        assertNotNull(afterAbort)
        assertEquals("Vorheriger aktiver Stand (v2) muss unverändert bleiben", 2, afterAbort!!.index.packageSequence)

        // Jetzt reguläre Aktivierung von v3 -> v2 bleibt als Rückfall erhalten
        val act3 = storeAfterRestart.stageAndActivate(v3, activatedAtUtc = "2027-04-20T15:05:00Z")
        assertTrue(act3 is LocalActivationResult.Activated)
        val stateV3 = storeAfterRestart.readActiveState()!!
        assertEquals(3, stateV3.activeSequence)
        assertNotNull("Vorheriges gültiges Paket v2 muss als Rückfall erhalten bleiben", stateV3.previousDirName)

        // Aktives v3-Paket auf Festplatte manipulieren -> automatischer Rückfall auf v2!
        val activeV3Bands = File(File(storeRoot, "packages"), "${stateV3.activeDirName}/bands.json")
        activeV3Bands.writeBytes(activeV3Bands.readBytes() + "CORRUPT".toByteArray())

        val recovered = storeAfterRestart.loadActiveOrFallbackPackage()
        assertNotNull("Bei korruptem v3 muss automatischer Rückfall auf v2 greifen", recovered)
        assertEquals(2, recovered!!.index.packageSequence)
        assertTrue(recovered.usedFallbackPackage)
    }

    // 7. Änderungshistorie: Neueste zuerst, keine Duplikate, Kategorienfilter, Favoriten-Kennzeichnung & Metadaten
    @Test
    fun test07_changeHistoryHelper_deduplicationSortingFilteringAndFavorites() {
        val bandArchEnemy = FestivalBand(
            id = "evt_rhz_2027_band_arch_enemy_live_1",
            name = "Arch Enemy",
            stage = "Rock Stage",
            startTime = LocalDateTime.of(2027, 7, 9, 21, 45),
            endTime = LocalDateTime.of(2027, 7, 9, 23, 0),
            dayDate = "2027-07-09",
            isFavorite = true,
            bandId = "band_arch_enemy",
            status = EventStatus.SHIFTED,
        )
        val bandGutalax = FestivalBand(
            id = "evt_rhz_2027_band_gutalax_live_1",
            name = "Gutalax",
            stage = "Bühne",
            startTime = null,
            endTime = null,
            dayDate = "2027-07-07",
            isFavorite = false,
            bandId = "band_gutalax",
            status = EventStatus.CANCELLED,
        )

        val src = DataSourceRef("src_1", "ROCKHARZ Festival", "https://www.rockharz-festival.com/bands")
        val e1 = ChangeLogEntry("chg_1", "rhz-2027", 2, "2027-04-10T10:00:00Z", ChangeType.PROGRAM_STATUS_CHANGE, null, null, "ANNOUNCED", "PARTIALLY_SCHEDULED", src)
        val e2 = ChangeLogEntry("chg_2", "rhz-2027", 2, "2027-04-12T10:05:00Z", ChangeType.BAND_CANCELLED, "band_gutalax", "evt_rhz_2027_band_gutalax_live_1", "Mi", "Abgesagt", src)
        val e3 = ChangeLogEntry("chg_3", "rhz-2027", 2, "2027-04-12T10:20:00Z", ChangeType.TIME_SHIFT, "band_arch_enemy", "evt_rhz_2027_band_arch_enemy_live_1", "Offen", "21:45 - 23:00", src)
        val eOtherYear = ChangeLogEntry("chg_2026", "rhz-2026", 1, "2026-06-01T10:00:00Z", ChangeType.NEW_BAND, "band_arch_enemy", null, null, "Arch Enemy", src)

        // Bewusst doppelte Einträge in active & pending übergeben
        val items = ChangeHistoryHelper.buildHistoryForYear(
            selectedYear = 2027,
            activeChangelog = listOf(e1, e2, e2, eOtherYear),
            pendingChangelog = listOf(e2, e3, e3),
            bandsInYear = listOf(bandArchEnemy, bandGutalax),
            favoriteEventIdsInYear = setOf(bandArchEnemy.id),
        )

        // Jahr 2026 ausgeschlossen, keine Duplikate -> exakt 3 Einträge, neueste zuerst (chg_3 -> chg_2 -> chg_1)
        assertEquals(3, items.size)
        assertEquals(listOf("chg_3", "chg_2", "chg_1"), items.map { it.entry.changeId })
        assertTrue("Arch Enemy muss als betroffener Favorit markiert sein", items[0].isFavoriteAffected)
        assertTrue("chg_3 aus pending muss als Vorschau markiert sein", items[0].isPendingPreview)
        assertEquals(bandArchEnemy, items[0].targetEvent)
        assertFalse(items[1].isFavoriteAffected)
        assertFalse(items[1].isPendingPreview)

        // Kategorienfilter
        assertEquals(1, items.count { ChangeHistoryHelper.matchesFilter(it, ChangeFilterCategory.FAVORITES) })
        assertEquals(1, items.count { ChangeHistoryHelper.matchesFilter(it, ChangeFilterCategory.CANCELLATIONS) })
        assertEquals(1, items.count { ChangeHistoryHelper.matchesFilter(it, ChangeFilterCategory.SCHEDULE) })
        assertEquals(1, items.count { ChangeHistoryHelper.matchesFilter(it, ChangeFilterCategory.FESTIVAL_META) })
    }

    // 8. Strikte Trennung der Produktiv- vs. Archiv-Test-Konfiguration
    @Test
    fun test08_environmentIsolationBetweenProductiveAndArchiveTest() {
        if (OnlineUpdateEnvironment.expectedChannel == "production") {
            assertFalse("Produktive Online-Aktivierung muss in Phase 08 gesperrt bleiben!", OnlineUpdateEnvironment.isOnlineActivationAllowed)
            assertFalse("Testsimulation darf in Produktion nicht aktiv sein!", OnlineUpdateEnvironment.isTestSimulationEnabled)
            assertTrue("Keine Testschlüssel im Produktiv-Build!", OnlineUpdateEnvironment.trustedKeys.isEmpty())
            assertTrue(OnlineUpdateEnvironment.getAvailableTestScenarios().isEmpty())
        } else {
            assertEquals("archive_test", OnlineUpdateEnvironment.expectedChannel)
            assertTrue(OnlineUpdateEnvironment.isOnlineActivationAllowed)
            assertTrue(OnlineUpdateEnvironment.isTestSimulationEnabled)
            assertTrue(OnlineUpdateEnvironment.trustedKeys.all { it.channel == "archive_test" })
        }
    }

    // 9. Phase 08A: Dauerhafter Sicherheitsboden überlebt lokalen Rückfall & blockiert Downgrades sowie inhaltsabweichende gleiche Sequenzen
    @Test
    fun test09_securityFloorSurvivesFallbackAndRejectsDowngradeAndSameSeqEquivocation() {
        val feedRoot = resolveProjectFile("src/archiveTest/resources/online_test_feed")
        val testKeys = listOf(
            TrustedSigningKey("rhz-archivetest-ed25519-v1", "iZN5/Xv+oaY8krX9GxbiIRHhHbl8w9UNSBSjU9WEV0M=", "archive_test", KeyStatus.ACTIVE),
            TrustedSigningKey("rhz-archivetest-ed25519-v2", "z75ewwarT8/SieRyiycRSs1OL4TEtjZ/Paxe4XjEIz0=", "archive_test", KeyStatus.ACTIVE),
        )

        fun loadVerified(scenario: String, minSeq: Int): VerifiedOnlinePackageResult.Valid {
            val dir = File(feedRoot, scenario)
            val res = OnlinePackageVerifier.verifyCompletePackage(
                indexBytes = File(dir, "package_index.json").readBytes(),
                signatureText = File(dir, "package_index.json.sig").readText(Charsets.UTF_8),
                fileBytesMap = loadDirectoryBytes(dir),
                trustedKeys = testKeys,
                expectedChannel = "archive_test",
                minPackageSequence = minSeq,
            )
            return res as VerifiedOnlinePackageResult.Valid
        }

        val storeRoot = tempFolder.newFolder("phase08a_floor_store")
        val store = LocalPackageStore(storeRoot, testKeys, "archive_test")

        val v2 = loadVerified("v2_update_available", 2)
        val v3 = loadVerified("v3_key_rotation", 3)

        assertTrue(store.stageAndActivate(v2, activatedAtUtc = "2027-04-12T11:00:00Z") is LocalActivationResult.Activated)
        val act3 = store.stageAndActivate(v3, activatedAtUtc = "2027-04-20T15:00:00Z") as LocalActivationResult.Activated
        assertEquals(3, store.readSecurityFloor().highestAcceptedSequence)
        assertEquals(3, store.readSecurityFloor().highestAcceptedYearVersions[2027])

        // v3 auf Festplatte beschädigen -> automatischer lokaler Rückfall auf v2
        val activeV3Bands = File(File(storeRoot, "packages"), "${act3.state.activeDirName}/bands.json")
        activeV3Bands.writeBytes(activeV3Bands.readBytes() + "BROKEN".toByteArray())

        val recovered = store.loadActiveOrFallbackPackage()
        assertNotNull("Rückfall auf v2 muss greifen", recovered)
        assertEquals(2, recovered!!.index.packageSequence)
        assertTrue(recovered.usedFallbackPackage)
        assertNotNull(recovered.fallbackReason)

        // Sicherheitsgrenze darf durch den Rückfall NICHT gesenkt worden sein!
        val floorAfterFallback = store.readSecurityFloor()
        assertEquals(3, floorAfterFallback.highestAcceptedSequence)
        assertEquals(3, floorAfterFallback.highestAcceptedYearVersions[2027])
        assertEquals(act3.indexSha256, floorAfterFallback.highestAcceptedIndexSha256)

        // Downgrade auf v2 über Online-Angebot bleibt trotz lokal aktivem v2 strikt abgelehnt!
        val downgradeBlocked = store.stageAndActivate(v2, activatedAtUtc = "2027-04-21T10:00:00Z")
        assertTrue("Online-Downgrade unterhalb Sicherheitsgrenze muss abgelehnt werden", downgradeBlocked is LocalActivationResult.Failed)

        // Inhaltsabweichendes Paket mit identischer Sequenz 3 -> strikt abgelehnt!
        val (altPriv, altPub) = generateEd25519Keypair()
        val altKeys = listOf(TrustedSigningKey("rhz-alt-k1", altPub, "archive_test", KeyStatus.ACTIVE))
        val (altV3Idx, altV3Sig, altV3Files) = signFileMap(
            fileMap = v3.fileBytesMap,
            priv = altPriv,
            keyId = "rhz-alt-k1",
            channel = "archive_test",
            sequence = 3,
            publishedAt = "2027-04-21T00:00:00Z",
        )
        val equivocationCheck = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = altV3Idx,
            signatureText = altV3Sig,
            fileBytesMap = altV3Files,
            trustedKeys = altKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 1,
            securityFloor = floorAfterFallback,
        )
        assertTrue("Abweichender Inhalt bei identischer Sequenz 3 muss abgelehnt werden", equivocationCheck is VerifiedOnlinePackageResult.Invalid)

        // Sequenz 4 mit niedrigerer Jahres-dataVersion (2027 -> v1 statt >= v3) -> strikt abgelehnt!
        val (seq4LowYearIdx, seq4LowYearSig, seq4LowYearFiles) = signFileMap(
            fileMap = loadDirectoryBytes(File(feedRoot, "v1_no_update")),
            priv = altPriv,
            keyId = "rhz-alt-k1",
            channel = "archive_test",
            sequence = 4,
            publishedAt = "2027-04-22T00:00:00Z",
        )
        val yearDowngradeCheck = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = seq4LowYearIdx,
            signatureText = seq4LowYearSig,
            fileBytesMap = seq4LowYearFiles,
            trustedKeys = altKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 1,
            securityFloor = floorAfterFallback,
        )
        assertTrue("Jahres-dataVersion-Rückschritt trotz höherer Sequenz muss abgelehnt werden", yearDowngradeCheck is VerifiedOnlinePackageResult.Invalid)

        // Identisches authentisches v3 darf zur Wiederherstellung aus dem Rückfall erneut aktiviert werden
        val reActivated = store.stageAndActivate(
            verified = v3,
            activatedAtUtc = "2027-04-21T12:00:00Z",
            expectedConfirmedIndexSha256 = act3.indexSha256,
        )
        assertTrue("Identisches authentisches v3 muss Wiederherstellung erlauben: $reActivated", reActivated is LocalActivationResult.Activated)
        assertFalse((reActivated as LocalActivationResult.Activated).state.isFallbackActive)

        // Auch wenn ALLE lokalen Pakete beschädigt sind (Rückfall auf gebündelte Assets -> null),
        // bleibt security_floor.json erhalten und defektes active_state.json wird bereinigt!
        val curState = store.readActiveState()!!
        val curBands = File(File(storeRoot, "packages"), "${curState.activeDirName}/bands.json")
        curBands.writeBytes(curBands.readBytes() + "CORRUPT_ALL".toByteArray())
        val prevDirName = curState.previousDirName
        if (prevDirName != null) {
            File(File(storeRoot, "packages"), "$prevDirName/bands.json").writeBytes("BROKEN".toByteArray())
        }
        assertNull("Ohne intaktes lokales Paket greift Rückfall auf gebündelte Assets", store.loadActiveOrFallbackPackage())
        assertNull("Defektes active_state.json muss nach Rückfall auf Basisstand bereinigt sein", store.readActiveState())
        assertEquals("Sicherheitsboden bleibt dauerhaft bei 3", 3, store.readSecurityFloor().highestAcceptedSequence)
    }

    // 10. Phase 08A: Identische Sequenz mit abweichendem Dateiinhalt strikt ablehnen
    @Test
    fun test10_sameSequenceDifferentContentRejected() {
        val assetsDir = resolveProjectFile("src/main/assets")
        val baseFiles = loadDirectoryBytes(assetsDir)
        val (priv, pub) = generateEd25519Keypair()
        val keys = listOf(TrustedSigningKey("rhz-k1", pub, "production", KeyStatus.ACTIVE))

        val (idx1, sig1, _) = signFileMap(baseFiles, priv, "rhz-k1", "production", 1)
        val parsed1 = (OnlinePackageVerifier.verifySignedIndex(idx1, sig1, keys, "production", 1) as SignedIndexVerificationResult.Valid).index

        val activeHashes = baseFiles.mapValues { FestivalDataPackageValidator.computeSha256(it.value).lowercase() }
        val activeSizes = baseFiles.mapValues { it.value.size.toLong() }
        val activeYears = parsed1.years.associate { it.year to it.dataVersion }

        // Identischer Stand -> 0 Fehler
        val okErrors = OnlinePackageVerifier.verifySameSequenceMatchesActiveContent(
            candidateIndex = parsed1,
            candidateIndexBytes = idx1,
            activeIndexBytes = idx1,
            activeFileHashes = activeHashes,
            activeFileSizes = activeSizes,
            activeYearVersions = activeYears,
            activeLatestYear = parsed1.latestYear,
        )
        assertTrue("Identischer Inhalt muss akzeptiert werden: $okErrors", okErrors.isEmpty())

        // Manipulierte bands.json unter identischer Sequenz 1 -> strikt abgelehnt!
        val modifiedFiles = LinkedHashMap(baseFiles)
        modifiedFiles["bands.json"] = baseFiles.getValue("bands.json") + byteArrayOf(0x0A)
        val (idxMod, sigMod, _) = signFileMap(modifiedFiles, priv, "rhz-k1", "production", 1)
        val parsedMod = (OnlinePackageVerifier.verifySignedIndex(idxMod, sigMod, keys, "production", 1) as SignedIndexVerificationResult.Valid).index

        val mismatchErrors = OnlinePackageVerifier.verifySameSequenceMatchesActiveContent(
            candidateIndex = parsedMod,
            candidateIndexBytes = idxMod,
            activeIndexBytes = null,
            activeFileHashes = activeHashes,
            activeFileSizes = activeSizes,
            activeYearVersions = activeYears,
            activeLatestYear = parsed1.latestYear,
        )
        assertTrue("Abweichender Dateiinhalt bei gleicher Sequenz muss abgelehnt werden", mismatchErrors.isNotEmpty())
    }

    // 11. Phase 08A: Aktivierung lehnt abweichenden bestätigten Paket-Hash ab
    @Test
    fun test11_stageAndActivateRejectsMismatchedConfirmedHash() {
        val feedRoot = resolveProjectFile("src/archiveTest/resources/online_test_feed")
        val testKeys = listOf(
            TrustedSigningKey("rhz-archivetest-ed25519-v1", "iZN5/Xv+oaY8krX9GxbiIRHhHbl8w9UNSBSjU9WEV0M=", "archive_test", KeyStatus.ACTIVE),
        )
        val dir = File(feedRoot, "v2_update_available")
        val v2 = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = File(dir, "package_index.json").readBytes(),
            signatureText = File(dir, "package_index.json.sig").readText(Charsets.UTF_8),
            fileBytesMap = loadDirectoryBytes(dir),
            trustedKeys = testKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 2,
        ) as VerifiedOnlinePackageResult.Valid

        val store = LocalPackageStore(tempFolder.newFolder("phase08a_hash_guard"), testKeys, "archive_test")
        val rejected = store.stageAndActivate(
            verified = v2,
            expectedConfirmedIndexSha256 = "0".repeat(64),
        )
        assertTrue("Abweichender bestätigter Paket-Hash muss Aktivierung verhindern", rejected is LocalActivationResult.Failed)
        assertNull(store.readActiveState())
    }

    // 12. Phase 08A: Generationen-Schutz (veraltete Prüfresultate) & konkurrierende Favoriten-Koordination
    @Test
    fun test12_sessionTrackerAndExclusiveFavoriteCoordination() = kotlinx.coroutines.runBlocking {
        val tracker = OnlineUpdateSessionTracker()
        val req1 = tracker.beginCheck()
        assertTrue(tracker.isCurrent(req1))

        val req2 = tracker.beginCheck()
        assertFalse("Verspätetes Ergebnis req1 darf neueren Zustand req2 nicht überschreiben", tracker.isCurrent(req1))
        assertTrue(tracker.isCurrent(req2))

        tracker.invalidateInFlightChecks()
        assertFalse("Nach Aktivierung/Reset ist auch req2 veraltet", tracker.isCurrent(req2))

        // Konkurrierende Favoriten-Speicherung & exklusive Aktivierung über FavoriteSaveCoordinator
        val eventsLog = java.util.Collections.synchronizedList(mutableListOf<String>())
        val fakePrefs = object : android.content.SharedPreferences {
            override fun getAll(): MutableMap<String, *> = mutableMapOf<String, Any>()
            override fun getString(key: String?, defValue: String?): String? = defValue
            override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
            override fun getInt(key: String?, defValue: Int): Int = defValue
            override fun getLong(key: String?, defValue: Long): Long = defValue
            override fun getFloat(key: String?, defValue: Float): Float = defValue
            override fun getBoolean(key: String?, defValue: Boolean): Boolean = defValue
            override fun contains(key: String?): Boolean = false
            override fun edit(): android.content.SharedPreferences.Editor = throw UnsupportedOperationException()
            override fun registerOnSharedPreferenceChangeListener(listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) {}
            override fun unregisterOnSharedPreferenceChangeListener(listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) {}
        }

        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
        val coordinator = FavoriteSaveCoordinator(
            scope = scope,
            prefs = fakePrefs,
            ioDispatcher = kotlinx.coroutines.Dispatchers.Default,
            saveAction = { _, _, favs, _ ->
                eventsLog.add("save_start:${favs.size}")
                Thread.sleep(30)
                eventsLog.add("save_end:${favs.size}")
                true
            },
            readPersistedAction = { _, _ -> emptySet() },
            alarmReconciler = { _, _, _ -> },
        )

        try {
            coordinator.enqueueSave(2027, setOf("evt_1"), setOf("evt_1"), emptyList(), false)
            coordinator.runExclusiveWithFavorites {
                eventsLog.add("activation_start")
                // Während Aktivierung läuft, wird ein weiterer Favorit eingereiht -> darf NICHT verschachtelt schreiben!
                coordinator.enqueueSave(2027, setOf("evt_1", "evt_2"), setOf("evt_1", "evt_2"), emptyList(), false)
                Thread.sleep(40)
                eventsLog.add("activation_end")
            }
            coordinator.awaitIdle()

            assertEquals(
                listOf("save_start:1", "save_end:1", "activation_start", "activation_end", "save_start:2", "save_end:2"),
                eventsLog,
            )
        } finally {
            coordinator.close()
        }
    }
}

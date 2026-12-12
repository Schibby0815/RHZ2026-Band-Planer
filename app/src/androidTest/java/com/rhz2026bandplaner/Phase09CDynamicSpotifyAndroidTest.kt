package com.rhz2026bandplaner

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rhz2026bandplaner.data.*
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
import java.security.SecureRandom
import java.util.Base64

/**
 * Android-Instrumentierungstest auf echter Android-Laufzeit (Phase 09C):
 * - Aktivierung eines Ed25519-signierten Updates mit neuer Band (NICHT in SpotifyHelper.VERIFIED_ARTIST_MAP!)
 * - Prüfung, dass SpotifyHelper den dynamisch verifizierten Direktlink aus dem aktivierten Paket nutzt
 * - Persistenz nach simuliertem Neustart, Favoritenerhalt, Downgrade- und Manipulationsschutz
 */
@RunWith(AndroidJUnit4::class)
class Phase09CDynamicSpotifyAndroidTest {

    private lateinit var context: Context
    private lateinit var testStoreRoot: File
    private lateinit var privKey: Ed25519PrivateKeyParameters
    private lateinit var trustedKeys: List<TrustedSigningKey>

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        testStoreRoot = File(context.cacheDir, "phase09c_android_test_${System.nanoTime()}")
        testStoreRoot.mkdirs()

        privKey = Ed25519PrivateKeyParameters(SecureRandom())
        val pubB64 = Base64.getEncoder().encodeToString(privKey.generatePublicKey().encoded)
        trustedKeys = listOf(
            TrustedSigningKey(
                keyId = "rhz-phase09c-androidtest-ed25519",
                publicKeyBase64 = pubB64,
                channel = "archive_test",
                status = KeyStatus.ACTIVE,
            )
        )
    }

    @After
    fun tearDown() {
        testStoreRoot.deleteRecursively()
    }

    @Test
    fun test01_signedUpdateActivatesNewBandWithDynamicVerifiedSpotifyLinkWithoutHardcodedEntry() {
        val testBandId = "band_sabaton"
        val testSpotifyId = "3o2dn2O0FCVsWDFSh8qxgG"
        val testSpotifyUrl = "https://open.spotify.com/artist/$testSpotifyId"

        assertFalse(
            "band_sabaton darf nicht fest in SpotifyHelper stehen",
            SpotifyHelper.isVerifiedArtistId(testSpotifyId),
        )

        val baseFiles = readBundledAssets()
        val v1Signed = signPackage(baseFiles, packageSequence = 1, dataVersion2027 = 1, publishedAt = "2027-05-01T12:00:00Z")

        val v2Files = buildPackageWithNewVerifiedBand(
            baseFiles = baseFiles,
            bandId = testBandId,
            bandName = "Sabaton",
            spotifyId = testSpotifyId,
            spotifyUrl = testSpotifyUrl,
            dataVersion2027 = 2,
        )
        val v2Signed = signPackage(v2Files, packageSequence = 2, dataVersion2027 = 2, publishedAt = "2027-05-07T12:00:00Z")

        val store = LocalPackageStore(testStoreRoot, trustedKeys = trustedKeys, expectedChannel = "archive_test")

        // 1. Basis-Paket #1 aktivieren
        val v1Res = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = v1Signed.first,
            signatureText = v1Signed.second,
            fileBytesMap = baseFiles,
            trustedKeys = trustedKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 1,
        ) as VerifiedOnlinePackageResult.Valid
        assertTrue(store.stageAndActivate(v1Res, "2027-05-01T12:05:00Z") is LocalActivationResult.Activated)

        // 2. Folge-Update #2 mit neuer Band + spotifyVerification aktivieren
        val floorAfterV1 = store.readSecurityFloor()
        val v2Res = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = v2Signed.first,
            signatureText = v2Signed.second,
            fileBytesMap = v2Files,
            trustedKeys = trustedKeys,
            expectedChannel = "archive_test",
            minPackageSequence = floorAfterV1.highestAcceptedSequence + 1,
            securityFloor = floorAfterV1,
        )
        assertTrue("Signiertes Folge-Update #2 muss auf Android verifizieren: $v2Res", v2Res is VerifiedOnlinePackageResult.Valid)
        assertTrue(
            store.stageAndActivate(v2Res as VerifiedOnlinePackageResult.Valid, "2027-05-07T12:05:00Z") is LocalActivationResult.Activated
        )

        // 3. Neustart simulieren (neue LocalPackageStore-Instanz liest signiertes Paket von Disk)
        val restartedStore = LocalPackageStore(testStoreRoot, trustedKeys = trustedKeys, expectedChannel = "archive_test")
        val active = restartedStore.loadActiveOrFallbackPackage()
        assertNotNull("Aktiviertes Paket #2 muss nach Neustart geladen werden", active)
        assertEquals(2, active!!.index.packageSequence)

        val repoSuccess = active.repositoryResult
        val sabaton = repoSuccess.bands.firstOrNull { it.bandId == testBandId }
        assertNotNull("Sabaton muss nach Neustart im aktivierten Paket vorhanden sein", sabaton)
        assertNotNull("spotifyVerification muss geladen sein", sabaton!!.spotifyVerification)

        val link = SpotifyHelper.resolveSpotifyLink(
            bandId = sabaton.bandId,
            bandName = sabaton.name,
            spotifyId = sabaton.spotifyId,
            spotifyUrl = sabaton.spotifyUrl,
            packageVerification = sabaton.spotifyVerification,
            isFromTrustedPackage = true,
        )
        assertTrue("Dynamisch verifizierter Spotify-Link muss auf Android aktiv sein", link.isVerified)
        assertEquals(testSpotifyUrl, link.url)

        // 4. Downgrade #2 -> #1 muss auf Android abgelehnt werden
        val floorAfterV2 = restartedStore.readSecurityFloor()
        val downgrade = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = v1Signed.first,
            signatureText = v1Signed.second,
            fileBytesMap = baseFiles,
            trustedKeys = trustedKeys,
            expectedChannel = "archive_test",
            minPackageSequence = floorAfterV2.highestAcceptedSequence + 1,
            securityFloor = floorAfterV2,
        )
        assertTrue("Downgrade #2 -> #1 muss abgelehnt werden", downgrade is VerifiedOnlinePackageResult.Invalid)

        // 5. Manipulation von bands.json muss auf Android abgelehnt werden
        val tamperedV2 = v2Files.toMutableMap()
        tamperedV2["bands.json"] = (String(tamperedV2.getValue("bands.json"), Charsets.UTF_8) + " ").toByteArray(Charsets.UTF_8)
        val tamperRes = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = v2Signed.first,
            signatureText = v2Signed.second,
            fileBytesMap = tamperedV2,
            trustedKeys = trustedKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 2,
        )
        assertTrue("Manipulierte bands.json muss abgelehnt werden", tamperRes is VerifiedOnlinePackageResult.Invalid)
    }

    private fun readBundledAssets(): Map<String, ByteArray> {
        val out = linkedMapOf<String, ByteArray>()
        val manifestBytes = context.assets.open("manifest.json").use { it.readBytes() }
        out["manifest.json"] = manifestBytes
        for (name in listOf("bands.json", "themes.json", "id_registry.json", "changelog.json")) {
            out[name] = context.assets.open(name).use { it.readBytes() }
        }
        val manifestObj = JSONObject(String(manifestBytes, Charsets.UTF_8))
        val years = manifestObj.getJSONArray("years")
        for (i in 0 until years.length()) {
            val dataUrl = years.getJSONObject(i).getString("dataUrl")
            out[dataUrl] = context.assets.open(dataUrl).use { it.readBytes() }
        }
        return out
    }

    private fun buildPackageWithNewVerifiedBand(
        baseFiles: Map<String, ByteArray>,
        bandId: String,
        bandName: String,
        spotifyId: String,
        spotifyUrl: String,
        dataVersion2027: Int,
    ): Map<String, ByteArray> {
        val files = baseFiles.toMutableMap()
        val evtId = "evt_rhz_2027_${bandId}_live_1"

        val bands = JSONArray(String(files.getValue("bands.json"), Charsets.UTF_8))
        bands.put(
            JSONObject().apply {
                put("bandId", bandId)
                put("name", bandName)
                put("alternativeNames", JSONArray().put(bandName))
                put("country", "Schweden")
                put("countryCode", "SE")
                put("foundedYear", 1999)
                put("genre", "Power Metal")
                put("subgenres", JSONArray().put("Heavy Metal"))
                put("description", "Schwedische Power-Metal-Band aus Falun.")
                put("trivia", "Phase-09C Android-Instrumentierungstest.")
                put("spotifyUrl", spotifyUrl)
                put("spotifyId", spotifyId)
                put(
                    "spotifyVerification",
                    JSONObject().apply {
                        put("status", "VERIFIED")
                        put("verifiedBandId", bandId)
                        put("verifiedSpotifyId", spotifyId)
                        put("verifiedAt", "2027-05-07T11:45:00Z")
                        put("approvalSha256", "b".repeat(64))
                        put("sourceUrl", spotifyUrl)
                    },
                )
                put("musicBrainzId", "39a31de6-763d-48b6-a45c-f7cfad58ffd8")
                put("wikidataId", "Q740159")
                put("logoUrl", JSONObject.NULL)
                put("images", JSONArray())
                put("sources", JSONArray())
            }
        )
        files["bands.json"] = (bands.toString(2) + "\n").toByteArray(Charsets.UTF_8)

        val reg = JSONObject(String(files.getValue("id_registry.json"), Charsets.UTF_8))
        reg.getJSONArray("bands").put(
            JSONObject().apply {
                put("bandId", bandId)
                put("canonicalName", bandName)
                put("knownAliases", JSONArray().put(bandName))
                put("internalSourceKey", "src_androidtest_$bandId")
                put("requiresManualReview", false)
                put("spotifyId", spotifyId)
                put("musicBrainzId", "39a31de6-763d-48b6-a45c-f7cfad58ffd8")
                put("wikidataId", "Q740159")
            }
        )
        reg.getJSONArray("events").put(
            JSONObject().apply {
                put("eventId", evtId)
                put("festivalId", "rhz-2027")
                put("bandId", bandId)
                put("type", "BAND")
                put("slotIndex", 1)
            }
        )
        files["id_registry.json"] = (reg.toString(2) + "\n").toByteArray(Charsets.UTF_8)

        val f2027 = JSONObject(String(files.getValue("json/festival_2027.json"), Charsets.UTF_8))
        f2027.put("dataVersion", dataVersion2027)
        f2027.put("publishedAt", "2027-05-07T12:00:00Z")
        f2027.getJSONArray("bandIds").put(bandId)
        f2027.getJSONArray("eventIds").put(evtId)
        f2027.getJSONArray("events").put(
            JSONObject().apply {
                put("eventId", evtId)
                put("bandId", bandId)
                put("festivalId", "rhz-2027")
                put("type", "BAND")
                put("dayDate", "2027-07-10")
                put("startTime", "2027-07-10T21:00")
                put("endTime", "2027-07-10T22:15")
                put("stage", "Rock Stage")
                put("status", "SCHEDULED")
                put("sources", JSONArray())
            }
        )
        val f2027Bytes = (f2027.toString(2) + "\n").toByteArray(Charsets.UTF_8)
        files["json/festival_2027.json"] = f2027Bytes

        val manifest = JSONObject(String(files.getValue("manifest.json"), Charsets.UTF_8))
        val years = manifest.getJSONArray("years")
        for (i in 0 until years.length()) {
            val y = years.getJSONObject(i)
            if (y.getInt("year") == 2027) {
                y.put("dataVersion", dataVersion2027)
                y.put("checksumSha256", FestivalDataPackageValidator.computeSha256(f2027Bytes))
            }
        }
        files["manifest.json"] = (manifest.toString(2) + "\n").toByteArray(Charsets.UTF_8)
        return files
    }

    private fun signPackage(
        files: Map<String, ByteArray>,
        packageSequence: Int,
        dataVersion2027: Int,
        publishedAt: String,
    ): Pair<ByteArray, String> {
        val manifest = JSONObject(String(files.getValue("manifest.json"), Charsets.UTF_8))
        val yearsOut = JSONArray()
        val mYears = manifest.getJSONArray("years")
        for (i in 0 until mYears.length()) {
            val y = mYears.getJSONObject(i)
            val yr = y.getInt("year")
            yearsOut.put(
                JSONObject().apply {
                    put("festivalId", y.getString("festivalId"))
                    put("year", yr)
                    put("dataVersion", if (yr == 2027) dataVersion2027 else y.getInt("dataVersion"))
                }
            )
        }
        val filesOut = JSONArray()
        files.keys.sorted().forEach { rel ->
            val bytes = files.getValue(rel)
            filesOut.put(
                JSONObject().apply {
                    put("path", rel)
                    put("sizeBytes", bytes.size)
                    put("sha256", FestivalDataPackageValidator.computeSha256(bytes))
                }
            )
        }
        val indexObj = JSONObject().apply {
            put("schemaVersion", 1)
            put("channel", "archive_test")
            put("packageSequence", packageSequence)
            put("publishedAt", publishedAt)
            put("keyId", "rhz-phase09c-androidtest-ed25519")
            put("latestYear", manifest.getInt("latestYear"))
            put("years", yearsOut)
            put("files", filesOut)
        }
        val indexBytes = (indexObj.toString(2) + "\n").toByteArray(Charsets.UTF_8)
        val signer = Ed25519Signer()
        signer.init(true, privKey)
        signer.update(indexBytes, 0, indexBytes.size)
        val sigB64 = Base64.getEncoder().encodeToString(signer.generateSignature())
        return indexBytes to (sigB64 + "\n")
    }
}

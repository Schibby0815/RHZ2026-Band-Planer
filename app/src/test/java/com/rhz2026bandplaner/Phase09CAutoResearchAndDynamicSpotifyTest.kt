package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.KeyStatus
import com.rhz2026bandplaner.data.LocalActivationResult
import com.rhz2026bandplaner.data.LocalPackageStore
import com.rhz2026bandplaner.data.OnlinePackageVerifier
import com.rhz2026bandplaner.data.PackageSecurityFloor
import com.rhz2026bandplaner.data.PackageValidationResult
import com.rhz2026bandplaner.data.SpotifyHelper
import com.rhz2026bandplaner.data.SpotifyVerification
import com.rhz2026bandplaner.data.TrustedSigningKey
import com.rhz2026bandplaner.data.VerifiedOnlinePackageResult
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class Phase09CAutoResearchAndDynamicSpotifyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val trustedArchiveTestKeys = listOf(
        TrustedSigningKey("rhz-archivetest-ed25519-v1", "iZN5/Xv+oaY8krX9GxbiIRHhHbl8w9UNSBSjU9WEV0M=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v2", "z75ewwarT8/SieRyiycRSs1OL4TEtjZ/Paxe4XjEIz0=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v3", "FnFp9/KuyxW70aozKM45vNIsnxm9WzWhQcPcq6Qe3QE=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v4", "2jdpa1Ndc6K2f5oRhfouy42tCvIDj2tutbcq8YzMEiY=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v5", "1vOgsmr/C2TpLnfT9BZrdpk/FYzM3lBU1nezUZvewqQ=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v6", "QhYgq0++09TXkrtLC8PSrPL08Hc1TRpPtqLlT/As+eM=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v7", "xGH+DCcmWsSyLKCrB2wpG+u+3kovREgGuKBQL7V2VGM=", "archive_test", KeyStatus.ACTIVE),
    )

    @Test
    fun test01_newBandInV8NotHardcodedInSpotifyHelperResolvesVerifiedArtistLink() {
        // Beweis: band_sabaton / 3o2dn2O0FCVsWDFSh8qxgG ist NICHT fest in SpotifyHelper verdrahtet!
        assertFalse(
            "band_sabaton darf nicht in der festen SpotifyHelper-Liste stehen",
            SpotifyHelper.isVerifiedArtistId("3o2dn2O0FCVsWDFSh8qxgG"),
        )
        assertFalse(
            "Ohne vertrauenswürdiges Datenpaket fällt band_sabaton sicher auf die Suche zurück",
            SpotifyHelper.resolveSpotifyLink(
                bandId = "band_sabaton",
                bandName = "Sabaton",
                spotifyId = "3o2dn2O0FCVsWDFSh8qxgG",
            ).isVerified,
        )

        val v8Dir = resolveAppFile("src/archiveTest/resources/online_test_feed/v8_new_band_spotify")
        val verified = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = File(v8Dir, "package_index.json").readBytes(),
            signatureText = File(v8Dir, "package_index.json.sig").readText(Charsets.UTF_8),
            fileBytesMap = loadDirectoryBytes(v8Dir),
            trustedKeys = trustedArchiveTestKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 8,
        )
        assertTrue("Paket #8 muss gültig verifizieren: $verified", verified is VerifiedOnlinePackageResult.Valid)
        val pkg = (verified as VerifiedOnlinePackageResult.Valid).validatedPackage

        val sabaton = pkg.bands.firstOrNull { it.bandId == "band_sabaton" }
        assertNotNull("band_sabaton muss in Paket #8 enthalten sein", sabaton)
        assertEquals("Sabaton", sabaton!!.name)
        assertEquals("SE", sabaton.countryCode)
        assertEquals(1999, sabaton.foundedYear)
        assertEquals("Power Metal", sabaton.genre)
        assertEquals("3o2dn2O0FCVsWDFSh8qxgG", sabaton.spotifyId)
        assertEquals("https://open.spotify.com/artist/3o2dn2O0FCVsWDFSh8qxgG", sabaton.spotifyUrl)
        assertNotNull("band_sabaton muss spotifyVerification tragen", sabaton.spotifyVerification)

        val link = SpotifyHelper.resolveSpotifyLink(
            bandId = sabaton.bandId,
            bandName = sabaton.name,
            spotifyId = sabaton.spotifyId,
            spotifyUrl = sabaton.spotifyUrl,
            packageVerification = sabaton.spotifyVerification,
            isFromTrustedPackage = true,
        )
        assertTrue("Verifizierte Band aus signiertem Paket #8 muss Direktlink erhalten", link.isVerified)
        assertEquals("https://open.spotify.com/artist/3o2dn2O0FCVsWDFSh8qxgG", link.url)
        assertNull("Verifizierte Künstlerseite benötigt keinen separaten App-Such-Fallback", link.appFallbackUri)

        // Unverifizierte Test-Band im selben Paket (Blind Guardian, spotifyId=null) bleibt Such-Fallback!
        // Mobiler Web-Fallback nutzt /search/results/<query> (verhindert /search/recent-Redirect),
        // nativer Spotify-App-Fallback nutzt spotify:search:<query>.
        val blindGuardian = pkg.bands.first { it.bandId == "band_blind_guardian" }
        assertNull(blindGuardian.spotifyVerification)
        val bgLink = SpotifyHelper.resolveSpotifyLink(
            bandId = blindGuardian.bandId,
            bandName = blindGuardian.name,
            spotifyId = blindGuardian.spotifyId,
            spotifyUrl = blindGuardian.spotifyUrl,
            packageVerification = blindGuardian.spotifyVerification,
            isFromTrustedPackage = true,
        )
        assertFalse(bgLink.isVerified)
        assertEquals("https://open.spotify.com/search/results/Blind%20Guardian", bgLink.url)
        assertEquals("spotify:search:Blind%20Guardian", bgLink.appFallbackUri)
    }

    @Test
    fun test02_untrustedOrTamperedSpotifyVerificationAlwaysFallsBackToSearch() {
        val validVer = SpotifyVerification(
            status = "VERIFIED",
            verifiedBandId = "band_sabaton",
            verifiedSpotifyId = "3o2dn2O0FCVsWDFSh8qxgG",
            verifiedAt = "2027-05-07T11:45:00Z",
            approvalSha256 = "a".repeat(64),
            sourceUrl = "https://open.spotify.com/artist/3o2dn2O0FCVsWDFSh8qxgG",
        )

        // 1. Nicht aus vertrauenswürdigem Paket
        val untrusted = SpotifyHelper.resolveSpotifyLink(
            bandId = "band_sabaton",
            bandName = "Sabaton",
            spotifyId = "3o2dn2O0FCVsWDFSh8qxgG",
            spotifyUrl = "https://open.spotify.com/artist/3o2dn2O0FCVsWDFSh8qxgG",
            packageVerification = validVer,
            isFromTrustedPackage = false,
        )
        assertFalse(untrusted.isVerified)
        assertTrue(untrusted.url.startsWith("https://open.spotify.com/search/"))

        // 2. Fehlende spotifyVerification trotz gültiger ID
        val noVer = SpotifyHelper.resolveSpotifyLink(
            bandId = "band_sabaton",
            bandName = "Sabaton",
            spotifyId = "3o2dn2O0FCVsWDFSh8qxgG",
            spotifyUrl = "https://open.spotify.com/artist/3o2dn2O0FCVsWDFSh8qxgG",
            packageVerification = null,
            isFromTrustedPackage = true,
        )
        assertFalse(noVer.isVerified)

        // 3. Falsche bandId in Verification
        val wrongBand = SpotifyHelper.resolveSpotifyLink(
            bandId = "band_other",
            bandName = "Other",
            spotifyId = "3o2dn2O0FCVsWDFSh8qxgG",
            spotifyUrl = "https://open.spotify.com/artist/3o2dn2O0FCVsWDFSh8qxgG",
            packageVerification = validVer,
            isFromTrustedPackage = true,
        )
        assertFalse(wrongBand.isVerified)

        // 4. Abweichende spotifyUrl
        val wrongUrl = SpotifyHelper.resolveSpotifyLink(
            bandId = "band_sabaton",
            bandName = "Sabaton",
            spotifyId = "3o2dn2O0FCVsWDFSh8qxgG",
            spotifyUrl = "https://open.spotify.com/artist/1111111111111111111111",
            packageVerification = validVer,
            isFromTrustedPackage = true,
        )
        assertFalse(wrongUrl.isVerified)

        // 5. Ungültige approvalSha256
        val badSha = SpotifyHelper.resolveSpotifyLink(
            bandId = "band_sabaton",
            bandName = "Sabaton",
            spotifyId = "3o2dn2O0FCVsWDFSh8qxgG",
            spotifyUrl = "https://open.spotify.com/artist/3o2dn2O0FCVsWDFSh8qxgG",
            packageVerification = validVer.copy(approvalSha256 = "not-a-sha256"),
            isFromTrustedPackage = true,
        )
        assertFalse(badSha.isVerified)

        // 6. Kollision mit bereits bekannter anderer Band (z. B. Accept-ID für neue Band)
        val acceptSpId = "3JDIAtVrJdQ7GFOX26LYpv"
        val collisionVer = validVer.copy(
            verifiedBandId = "band_fake_clone",
            verifiedSpotifyId = acceptSpId,
            sourceUrl = "https://open.spotify.com/artist/$acceptSpId",
        )
        val collision = SpotifyHelper.resolveSpotifyLink(
            bandId = "band_fake_clone",
            bandName = "Fake Clone",
            spotifyId = acceptSpId,
            spotifyUrl = "https://open.spotify.com/artist/$acceptSpId",
            packageVerification = collisionVer,
            isFromTrustedPackage = true,
        )
        assertFalse("Kollision mit bestehender Band-Spotify-ID muss abgelehnt werden", collision.isVerified)
    }

    @Test
    fun test03_packageValidatorRejectsTamperedOrUnregisteredSpotifyVerification() {
        val v8Dir = resolveAppFile("src/archiveTest/resources/online_test_feed/v8_new_band_spotify")
        val baseFiles = loadDirectoryBytes(v8Dir)

        // Fall A: verifiedBandId manipuliert
        val bandsArrA = JSONArray(String(baseFiles.getValue("bands.json"), Charsets.UTF_8))
        for (i in 0 until bandsArrA.length()) {
            val b = bandsArrA.getJSONObject(i)
            if (b.getString("bandId") == "band_sabaton") {
                b.getJSONObject("spotifyVerification").put("verifiedBandId", "band_accept")
            }
        }
        val filesA = baseFiles.toMutableMap().apply {
            put("bands.json", bandsArrA.toString(2).toByteArray(Charsets.UTF_8))
        }
        val resA = FestivalDataPackageValidator.validatePackageFiles(
            fileMap = filesA,
            expectedManifestSha256 = FestivalDataPackageValidator.computeSha256(filesA.getValue("manifest.json")),
            expectedPackageChecksums = filesA.mapValues { FestivalDataPackageValidator.computeSha256(it.value) },
        )
        assertTrue("Manipulierte verifiedBandId muss abgelehnt werden", resA is PackageValidationResult.Error)

        // Fall B: spotifyId aus id_registry.json entfernt
        val regObjB = JSONObject(String(baseFiles.getValue("id_registry.json"), Charsets.UTF_8))
        val regBands = regObjB.getJSONArray("bands")
        for (i in 0 until regBands.length()) {
            val rb = regBands.getJSONObject(i)
            if (rb.getString("bandId") == "band_sabaton") {
                rb.remove("spotifyId")
            }
        }
        val filesB = baseFiles.toMutableMap().apply {
            put("id_registry.json", regObjB.toString(2).toByteArray(Charsets.UTF_8))
        }
        val resB = FestivalDataPackageValidator.validatePackageFiles(
            fileMap = filesB,
            expectedManifestSha256 = FestivalDataPackageValidator.computeSha256(filesB.getValue("manifest.json")),
            expectedPackageChecksums = filesB.mapValues { FestivalDataPackageValidator.computeSha256(it.value) },
        )
        assertTrue("Fehlende spotifyId in id_registry.json muss bei spotifyVerification abgelehnt werden", resB is PackageValidationResult.Error)
    }

    @Test
    fun test04_signedV8VerifiesMonotonicallyAfterV7AndV3AndRejectsDowngradeAndTamper() {
        val feedRoot = resolveAppFile("src/archiveTest/resources/online_test_feed")
        val v3Dir = File(feedRoot, "v3_key_rotation")
        val v7Dir = File(feedRoot, "v7_band_profiles_rauhbein")
        val v8Dir = File(feedRoot, "v8_new_band_spotify")

        fun verifyDir(dir: File, minSeq: Int, floor: PackageSecurityFloor?): VerifiedOnlinePackageResult {
            return OnlinePackageVerifier.verifyCompletePackage(
                indexBytes = File(dir, "package_index.json").readBytes(),
                signatureText = File(dir, "package_index.json.sig").readText(Charsets.UTF_8),
                fileBytesMap = loadDirectoryBytes(dir),
                trustedKeys = trustedArchiveTestKeys,
                expectedChannel = "archive_test",
                minPackageSequence = minSeq,
                securityFloor = floor,
            )
        }

        val storeDir = tempFolder.newFolder("phase09c_v7_to_v8_store")
        val store = LocalPackageStore(storeDir, trustedKeys = trustedArchiveTestKeys, expectedChannel = "archive_test")

        // Aktivierung #7 -> #8 ohne Zurücksetzen des Sicherheitsbodens
        val v7Res = verifyDir(v7Dir, minSeq = 1, floor = null) as VerifiedOnlinePackageResult.Valid
        assertTrue(store.stageAndActivate(v7Res, "2027-05-06T12:05:00Z") is LocalActivationResult.Activated)

        val floorAfterV7 = store.readSecurityFloor()
        assertEquals(7, floorAfterV7.highestAcceptedSequence)
        assertEquals(7, floorAfterV7.highestAcceptedYearVersions[2027])

        val v8Res = verifyDir(v8Dir, minSeq = floorAfterV7.highestAcceptedSequence + 1, floor = floorAfterV7)
        assertTrue("v8 muss nach v7 verifizieren: $v8Res", v8Res is VerifiedOnlinePackageResult.Valid)
        val v8Valid = v8Res as VerifiedOnlinePackageResult.Valid
        assertEquals(8, v8Valid.index.packageSequence)
        assertEquals("rhz-archivetest-ed25519-v7", v8Valid.index.keyId)
        assertEquals(8, v8Valid.validatedPackage.manifest.years.first { it.year == 2027 }.dataVersion)
        assertEquals(169, v8Valid.validatedPackage.bands.size)

        assertTrue(store.stageAndActivate(v8Valid, "2027-05-07T12:05:00Z") is LocalActivationResult.Activated)

        // Persistenz über simulierten Neustart (neue LocalPackageStore-Instanz auf demselben Ordner)
        val reloadedStore = LocalPackageStore(storeDir, trustedKeys = trustedArchiveTestKeys, expectedChannel = "archive_test")
        val loaded = reloadedStore.loadActiveOrFallbackPackage()
        assertNotNull("Aktiviertes Paket #8 muss nach Neustart geladen werden", loaded)
        assertEquals(8, loaded!!.index.packageSequence)
        val floorAfterV8 = reloadedStore.readSecurityFloor()
        assertEquals(8, floorAfterV8.highestAcceptedSequence)

        // Downgrade #8 -> #7 muss abgelehnt werden
        val downgrade = verifyDir(v7Dir, minSeq = floorAfterV8.highestAcceptedSequence + 1, floor = floorAfterV8)
        assertTrue("Downgrade #8 -> #7 muss abgelehnt werden", downgrade is VerifiedOnlinePackageResult.Invalid)

        // Manipulation von bands.json in #8 muss abgelehnt werden
        val tampered = loadDirectoryBytes(v8Dir).toMutableMap()
        tampered["bands.json"] = (String(tampered.getValue("bands.json"), Charsets.UTF_8) + " ").toByteArray(Charsets.UTF_8)
        val tamperedRes = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = File(v8Dir, "package_index.json").readBytes(),
            signatureText = File(v8Dir, "package_index.json.sig").readText(Charsets.UTF_8),
            fileBytesMap = tampered,
            trustedKeys = trustedArchiveTestKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 8,
        )
        assertTrue("Manipulierte v8 bands.json muss abgelehnt werden", tamperedRes is VerifiedOnlinePackageResult.Invalid)

        // Auch direkter Sprung #3 -> #8 funktioniert ohne Reset
        val directDir = tempFolder.newFolder("phase09c_v3_to_v8_store")
        val directStore = LocalPackageStore(directDir, trustedKeys = trustedArchiveTestKeys, expectedChannel = "archive_test")
        val v3Res = verifyDir(v3Dir, minSeq = 1, floor = null) as VerifiedOnlinePackageResult.Valid
        assertTrue(directStore.stageAndActivate(v3Res, "2027-04-20T15:00:00Z") is LocalActivationResult.Activated)
        val floorAfterV3 = directStore.readSecurityFloor()
        val v8FromV3 = verifyDir(v8Dir, minSeq = floorAfterV3.highestAcceptedSequence + 1, floor = floorAfterV3)
        assertTrue("Direktupdate #3 -> #8 muss gültig sein: $v8FromV3", v8FromV3 is VerifiedOnlinePackageResult.Valid)
    }

    @Test
    fun test05_noV8TestBandLeakInMainOrArchiveAssetsAndHistoricalV1ToV7Valid() {
        val mainBands = File(resolveAppFile("src/main/assets"), "bands.json").readText(Charsets.UTF_8)
        val archBands = File(resolveAppFile("src/archiveTest/assets"), "bands.json").readText(Charsets.UTF_8)
        assertFalse("band_sabaton darf nicht in main/assets leaken", mainBands.contains("band_sabaton"))
        assertFalse("band_sabaton darf nicht in archiveTest/assets leaken", archBands.contains("band_sabaton"))

        // Alle historischen signierten Pakete #1-#7 bleiben unverändert valide
        val feedRoot = resolveAppFile("src/archiveTest/resources/online_test_feed")
        val historicalDirs = listOf(
            "v1_no_update" to 1,
            "v2_update_available" to 2,
            "v3_key_rotation" to 3,
            "v4_alarm_update" to 4,
            "v5_band_profiles" to 5,
            "v6_band_profiles_editorial" to 6,
            "v7_band_profiles_rauhbein" to 7,
        )
        for ((dirName, seq) in historicalDirs) {
            val d = File(feedRoot, dirName)
            val res = OnlinePackageVerifier.verifyCompletePackage(
                indexBytes = File(d, "package_index.json").readBytes(),
                signatureText = File(d, "package_index.json.sig").readText(Charsets.UTF_8),
                fileBytesMap = loadDirectoryBytes(d),
                trustedKeys = trustedArchiveTestKeys,
                expectedChannel = "archive_test",
                minPackageSequence = seq,
            )
            assertTrue("Historisches Paket $dirName muss unverändert valide sein: $res", res is VerifiedOnlinePackageResult.Valid)
        }
    }

    private fun resolveAppFile(relativePath: String): File {
        val direct = File(relativePath)
        if (direct.exists()) return direct
        val fromRoot = File("app", relativePath)
        if (fromRoot.exists()) return fromRoot
        throw AssertionError("Datei nicht gefunden: $relativePath")
    }

    private fun loadDirectoryBytes(dir: File): Map<String, ByteArray> {
        val out = linkedMapOf<String, ByteArray>()
        dir.walkTopDown()
            .filter { it.isFile }
            .sortedBy { it.relativeTo(dir).invariantSeparatorsPath }
            .forEach { file ->
                val rel = file.relativeTo(dir).invariantSeparatorsPath
                if (rel != "package_index.json" && rel != "package_index.json.sig") {
                    out[rel] = file.readBytes()
                }
            }
        return out
    }
}

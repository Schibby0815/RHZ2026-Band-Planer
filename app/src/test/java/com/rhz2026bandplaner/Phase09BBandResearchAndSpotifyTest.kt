package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.BundledPackageChecksums
import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.KeyStatus
import com.rhz2026bandplaner.data.LocalActivationResult
import com.rhz2026bandplaner.data.LocalPackageStore
import com.rhz2026bandplaner.data.OnlinePackageVerifier
import com.rhz2026bandplaner.data.PackageSecurityFloor
import com.rhz2026bandplaner.data.PackageValidationResult
import com.rhz2026bandplaner.data.SpotifyHelper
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

class Phase09BBandResearchAndSpotifyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val expectedFallbackBandIds = setOf(
        "band_grabenschlampen",
        "band_ernie_fleetenkieker",
        "band_third_class_party",
    )

    private val trustedArchiveTestKeys = listOf(
        TrustedSigningKey("rhz-archivetest-ed25519-v1", "iZN5/Xv+oaY8krX9GxbiIRHhHbl8w9UNSBSjU9WEV0M=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v2", "z75ewwarT8/SieRyiycRSs1OL4TEtjZ/Paxe4XjEIz0=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v3", "FnFp9/KuyxW70aozKM45vNIsnxm9WzWhQcPcq6Qe3QE=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v4", "2jdpa1Ndc6K2f5oRhfouy42tCvIDj2tutbcq8YzMEiY=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v5", "1vOgsmr/C2TpLnfT9BZrdpk/FYzM3lBU1nezUZvewqQ=", "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v6", "QhYgq0++09TXkrtLC8PSrPL08Hc1TRpPtqLlT/As+eM=", "archive_test", KeyStatus.ACTIVE),
    )

    @Test
    fun test01_candidateResearchFilesCoverAll167UniqueBands() {
        val repoRoot = resolveRepoRoot()
        val researchDir = File(repoRoot, "docs/band_research")
        val f2025 = File(researchDir, "band_profiles_2025.json")
        val f2026 = File(researchDir, "band_profiles_2026.json")
        val f2027 = File(researchDir, "band_profiles_2027.json")
        assertTrue("band_profiles_2025.json muss existieren", f2025.isFile)
        assertTrue("band_profiles_2026.json muss existieren", f2026.isFile)
        assertTrue("band_profiles_2027.json muss existieren", f2027.isFile)

        val arr2025 = JSONArray(f2025.readText(Charsets.UTF_8))
        val arr2026 = JSONArray(f2026.readText(Charsets.UTF_8))
        val arr2027 = JSONArray(f2027.readText(Charsets.UTF_8))
        assertEquals(59, arr2025.length())
        assertEquals(58, arr2026.length())
        assertEquals(50, arr2027.length())

        val allIds = mutableSetOf<String>()
        for (arr in listOf(arr2025, arr2026, arr2027)) {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val bid = obj.getString("bandId")
                assertTrue("Doppelte bandId in Kandidatenbestand: $bid", allIds.add(bid))
                assertTrue("Quellen fehlen für $bid", obj.getJSONArray("sources").length() >= 1)
            }
        }
        assertEquals(167, allIds.size)
    }

    @Test
    fun test02_bundledAssetsMainAndArchiveAreCompleteConsistentAndImageFree() {
        val mainDir = resolveAppFile("src/main/assets")
        val archiveDir = resolveAppFile("src/archiveTest/assets")

        val mainFiles = loadDirectoryBytes(mainDir)
        val mainValidation = FestivalDataPackageValidator.validatePackageFiles(
            fileMap = mainFiles,
            expectedManifestSha256 = BundledPackageChecksums.EXPECTED_MANIFEST_SHA256,
            expectedPackageChecksums = BundledPackageChecksums.EXPECTED_CHECKSUMS,
        )
        assertTrue("Main-Assets müssen valide sein: $mainValidation", mainValidation is PackageValidationResult.Success)
        val mainPkg = mainValidation as PackageValidationResult.Success
        assertEquals(listOf(2027, 2026), mainPkg.manifest.years.map { it.year })
        assertFalse("Main-Assets dürfen festival_2025.json nicht enthalten", File(mainDir, "json/festival_2025.json").exists())
        assertEquals(108, mainPkg.bands.size)

        val archiveFiles = loadDirectoryBytes(archiveDir)
        val archiveChecksums = archiveFiles.mapValues { FestivalDataPackageValidator.computeSha256(it.value) }
        val archiveValidation = FestivalDataPackageValidator.validatePackageFiles(
            fileMap = archiveFiles,
            expectedManifestSha256 = archiveChecksums.getValue("manifest.json"),
            expectedPackageChecksums = archiveChecksums,
        )
        assertTrue("ArchiveTest-Assets müssen valide sein: $archiveValidation", archiveValidation is PackageValidationResult.Success)
        val archivePkg = archiveValidation as PackageValidationResult.Success
        assertEquals(listOf(2027, 2026, 2025), archivePkg.manifest.years.map { it.year })
        assertEquals(167, archivePkg.bands.size)
        assertEquals(
            "a6b7c256dbdd291e8c804cda8c51990451629bea26ef9991603134c573eeea31",
            archiveChecksums.getValue("bands.json"),
        )

        // Exakte Event-Zahlen pro Jahr (unveränderte Festivalprogramme)
        val eventsByYear = archivePkg.yearDataList.associate { it.first.year to it.second.size }
        assertEquals(99, eventsByYear[2025])
        assertEquals(96, eventsByYear[2026])
        assertEquals(50, eventsByYear[2027])

        // Strikte Konsistenz aller 108 gemeinsamen Bands zwischen main und archiveTest
        val archiveById = archivePkg.bands.associateBy { it.bandId }
        for (mainBand in mainPkg.bands) {
            val archBand = archiveById[mainBand.bandId]
            assertNotNull("Gemeinsame Band fehlt in archiveTest: ${mainBand.bandId}", archBand)
            assertEquals("Abweichung zwischen main und archiveTest für ${mainBand.bandId}", mainBand, archBand)
        }

        // Vollständigkeits- & Qualitätsprüfung für alle 167 Bandprofile
        var verifiedSpotifyInAssets = 0
        var fallbackSpotifyInAssets = 0
        for (band in archivePkg.bands) {
            val bid = band.bandId
            assertFalse("Land fehlt für $bid", band.country.isNullOrBlank())
            if (band.country == "International") {
                assertNull("International-Band $bid sollte keinen einzelnen ISO-Code erzwingen", band.countryCode)
            } else {
                assertTrue(
                    "ISO-Ländercode ungültig für $bid: ${band.countryCode}",
                    band.countryCode != null && Regex("^[A-Z]{2}$").matches(band.countryCode),
                )
            }
            assertFalse("Genre fehlt für $bid", band.genre.isNullOrBlank())
            assertFalse("Placeholder-Genre für $bid", band.genre.equals("Noch offen", ignoreCase = true))
            assertTrue("Subgenres fehlen für $bid", band.subgenres.isNotEmpty())
            assertTrue(
                "Kurzbeschreibung zu kurz für $bid (${band.description?.length})",
                (band.description?.trim()?.length ?: 0) >= 40,
            )
            assertFalse(
                "Placeholder-Beschreibung für $bid",
                band.description!!.contains("Band (2025)") || band.description.contains("Noch offen"),
            )
            assertTrue(
                "Trivia zu kurz für $bid (${band.trivia?.length})",
                (band.trivia?.trim()?.length ?: 0) >= 25,
            )
            assertTrue("Quellen fehlen für $bid", band.sources.isNotEmpty())
            for (src in band.sources) {
                assertTrue("Unsichere Quell-URL für $bid: ${src.url}", src.url?.startsWith("https://") == true)
                assertFalse("fetchedAt fehlt für $bid", src.fetchedAt.isNullOrBlank())
            }
            // Ab Phase 09D: Nur die 11 geprüften Pilotbands haben verifizierte Fotos, alle anderen bleiben leer; keine Logos
            val expectedPilotImageBands = setOf(
                "band_heavysaurus", "band_feuerschwanz", "band_kreator", "band_doro",
                "band_arch_enemy", "band_accept", "band_gutalax", "band_coppelius",
                "band_apocalyptica", "band_aephanemer", "band_powerwolf",
            )
            if (bid in expectedPilotImageBands) {
                assertEquals("Geprüfte Pilotband $bid muss genau 1 freigegebenes Foto besitzen", 1, band.images.size)
                assertTrue("Pilotbild für $bid muss nach Paketprüfung freigegeben sein", band.images.first().isApproved)
            } else {
                assertTrue("Nicht-Pilotband $bid muss weiterhin bildfrei sein", band.images.isEmpty())
            }
            assertNull("logoUrl muss weiterhin null sein für $bid", band.logoUrl)

            if (bid in expectedFallbackBandIds) {
                assertNull("Fallback-Band $bid darf keine spotifyId haben", band.spotifyId)
                assertNull("Fallback-Band $bid darf keine spotifyUrl haben", band.spotifyUrl)
                fallbackSpotifyInAssets++
            } else {
                assertNotNull("spotifyId fehlt für $bid", band.spotifyId)
                assertEquals(
                    "https://open.spotify.com/artist/${band.spotifyId}",
                    band.spotifyUrl,
                )
                verifiedSpotifyInAssets++
            }
        }
        assertEquals(164, verifiedSpotifyInAssets)
        assertEquals(3, fallbackSpotifyInAssets)
    }

    @Test
    fun test03_spotifyHelperMatchesAll164VerifiedArtistsAnd3FallbacksSafely() {
        assertEquals(164, SpotifyHelper.VERIFIED_ARTIST_MAP.size)

        val archiveDir = resolveAppFile("src/archiveTest/assets")
        val bandsArr = JSONArray(File(archiveDir, "bands.json").readText(Charsets.UTF_8))
        assertEquals(167, bandsArr.length())

        var verifiedCount = 0
        var fallbackCount = 0
        for (i in 0 until bandsArr.length()) {
            val b = bandsArr.getJSONObject(i)
            val bid = b.getString("bandId")
            val name = b.getString("name")
            val spId = if (b.isNull("spotifyId")) null else b.getString("spotifyId")
            val resolved = SpotifyHelper.resolveSpotifyLink(bid, name, spId)

            if (bid in expectedFallbackBandIds) {
                assertFalse("Fallback-Band $bid darf nicht als verifiziert gelten", resolved.isVerified)
                assertTrue(resolved.url.startsWith("https://open.spotify.com/search/"))
                fallbackCount++
            } else {
                assertTrue("Band $bid ($name) muss als Spotify-verifiziert gelten", resolved.isVerified)
                assertEquals("https://open.spotify.com/artist/$spId", resolved.url)
                assertTrue("Spotify-ID $spId muss in VERIFIED_ARTISTS sein", SpotifyHelper.isVerifiedArtistId(spId))
                verifiedCount++
            }
        }
        assertEquals(164, verifiedCount)
        assertEquals(3, fallbackCount)

        // Mismatch-Schutz: Falsche Spotify-ID für bekannte Band fällt sicher auf Suchlink zurück
        val mismatch = SpotifyHelper.resolveSpotifyLink("band_accept", "Accept", "3pulcT2wt7FEG10lQlqDJL")
        assertFalse(mismatch.isVerified)
        assertTrue(mismatch.url.startsWith("https://open.spotify.com/search/"))

        // Gleichnamige Künstler eindeutig unterschieden
        assertEquals("https://open.spotify.com/artist/4R6XPuqGShFESRVkCePaxj", SpotifyHelper.resolveSpotifyLink("band_dogma", "Dogma").url)
        assertEquals("https://open.spotify.com/artist/1GcIqiLEyWGgVdglxShjZ3", SpotifyHelper.resolveSpotifyLink("band_defects", "Defects").url)
        assertEquals("https://open.spotify.com/artist/28NEaGWW9MKwryzTsFX8ko", SpotifyHelper.resolveSpotifyLink("band_arctis", "Arctis").url)
        assertEquals("https://open.spotify.com/artist/0aid1vDJX1Ao4fgm3lUREs", SpotifyHelper.resolveSpotifyLink("band_hagane", "Hagane").url)
        assertEquals("https://open.spotify.com/artist/2cqlQm5f8HXjQ7LCMVsZ7f", SpotifyHelper.resolveSpotifyLink("band_jayler", "Jayler").url)
        assertEquals("https://open.spotify.com/artist/16MG8AG1y22HDmY8IoI5lY", SpotifyHelper.resolveSpotifyLink("band_vulvarine", "Vulvarine").url)
        assertEquals("https://open.spotify.com/artist/1epGwdbjU7JSGVBHlqptpx", SpotifyHelper.resolveSpotifyLink("band_abbath_performs_immortal", "Abbath performs Immortal").url)
    }

    @Test
    fun test04_signedV5BandProfilesVerifiesMonotonicallyAfterV4WithoutResettingFloor() {
        val feedRoot = resolveAppFile("src/archiveTest/resources/online_test_feed")
        val v3Dir = File(feedRoot, "v3_key_rotation")
        val v4Dir = File(feedRoot, "v4_alarm_update")
        val v5Dir = File(feedRoot, "v5_band_profiles")
        assertTrue("v3_key_rotation muss unverändert existieren", v3Dir.isDirectory)
        assertTrue("v4_alarm_update muss unverändert existieren", v4Dir.isDirectory)
        assertTrue("v5_band_profiles muss existieren", v5Dir.isDirectory)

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

        val storeDir = tempFolder.newFolder("phase09b_v3_v4_v5_store")
        val store = LocalPackageStore(storeDir, trustedKeys = trustedArchiveTestKeys, expectedChannel = "archive_test")

        // Aktivierung #3 -> #4 -> #5 ohne Zurücksetzen des Sicherheitsbodens
        val v3Res = verifyDir(v3Dir, minSeq = 1, floor = null) as VerifiedOnlinePackageResult.Valid
        assertTrue(store.stageAndActivate(v3Res, "2027-04-20T15:00:00Z") is LocalActivationResult.Activated)

        val floorAfterV3 = store.readSecurityFloor()
        val v4Res = verifyDir(v4Dir, minSeq = floorAfterV3.highestAcceptedSequence + 1, floor = floorAfterV3) as VerifiedOnlinePackageResult.Valid
        assertTrue(store.stageAndActivate(v4Res, "2027-04-25T16:05:00Z") is LocalActivationResult.Activated)

        val floorAfterV4 = store.readSecurityFloor()
        assertEquals(4, floorAfterV4.highestAcceptedSequence)
        assertEquals(4, floorAfterV4.highestAcceptedYearVersions[2027])

        val v5Verified = verifyDir(v5Dir, minSeq = floorAfterV4.highestAcceptedSequence + 1, floor = floorAfterV4)
        assertTrue("v5_band_profiles muss strikt monoton nach #4 verifizieren: $v5Verified", v5Verified is VerifiedOnlinePackageResult.Valid)
        val v5Valid = v5Verified as VerifiedOnlinePackageResult.Valid
        assertEquals(5, v5Valid.index.packageSequence)
        assertEquals("rhz-archivetest-ed25519-v4", v5Valid.index.keyId)
        assertEquals(5, v5Valid.validatedPackage.manifest.years.first { it.year == 2027 }.dataVersion)
        assertEquals(1, v5Valid.validatedPackage.manifest.years.first { it.year == 2026 }.dataVersion)
        assertEquals(1, v5Valid.validatedPackage.manifest.years.first { it.year == 2025 }.dataVersion)
        assertEquals(168, v5Valid.validatedPackage.bands.size)

        // Auch direkter Sprung #3 -> #5 (wie auf dem bestehenden Emulator mit aktivem #3) funktioniert ohne Reset!
        val directStoreDir = tempFolder.newFolder("phase09b_v3_to_v5_direct_store")
        val directStore = LocalPackageStore(directStoreDir, trustedKeys = trustedArchiveTestKeys, expectedChannel = "archive_test")
        assertTrue(directStore.stageAndActivate(v3Res, "2027-04-20T15:00:00Z") is LocalActivationResult.Activated)
        val directFloor = directStore.readSecurityFloor()
        val v5FromV3 = verifyDir(v5Dir, minSeq = directFloor.highestAcceptedSequence + 1, floor = directFloor)
        assertTrue("Direktupdate #3 -> #5 muss gültig sein: $v5FromV3", v5FromV3 is VerifiedOnlinePackageResult.Valid)
        assertTrue(directStore.stageAndActivate(v5FromV3 as VerifiedOnlinePackageResult.Valid, "2027-05-01T12:05:00Z") is LocalActivationResult.Activated)
        assertEquals(5, directStore.readSecurityFloor().highestAcceptedSequence)

        // Aktivierung von #5 im regulären Store + Ablehnung von Downgrade auf #4 & Manipulation
        assertTrue(store.stageAndActivate(v5Valid, "2027-05-01T12:05:00Z") is LocalActivationResult.Activated)
        val floorAfterV5 = store.readSecurityFloor()
        assertEquals(5, floorAfterV5.highestAcceptedSequence)
        assertEquals(5, floorAfterV5.highestAcceptedYearVersions[2027])

        val downgradeToV4 = verifyDir(v4Dir, minSeq = floorAfterV5.highestAcceptedSequence + 1, floor = floorAfterV5)
        assertTrue("Downgrade #5 -> #4 muss abgelehnt werden", downgradeToV4 is VerifiedOnlinePackageResult.Invalid)

        val tampered = loadDirectoryBytes(v5Dir).toMutableMap()
        tampered["bands.json"] = (tampered.getValue("bands.json").toString(Charsets.UTF_8) + " ").toByteArray(Charsets.UTF_8)
        val tamperedRes = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = File(v5Dir, "package_index.json").readBytes(),
            signatureText = File(v5Dir, "package_index.json.sig").readText(Charsets.UTF_8),
            fileBytesMap = tampered,
            trustedKeys = trustedArchiveTestKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 5,
        )
        assertTrue("Manipulierte v5 bands.json muss abgelehnt werden", tamperedRes is VerifiedOnlinePackageResult.Invalid)
    }

    @Test
    fun test05_editorialCorrectionsAndConflictAuditRegisterAreConsistentAcrossAssets() {
        val repoRoot = resolveRepoRoot()
        val auditFile = File(repoRoot, "docs/band_research/source_conflict_resolutions.json")
        assertTrue("source_conflict_resolutions.json muss im Repo existieren", auditFile.isFile)
        val auditJson = JSONObject(auditFile.readText(Charsets.UTF_8))
        val resolutions = auditJson.getJSONArray("resolutions")
        val summary = auditJson.getJSONObject("summaryCounts")
        assertEquals(167, auditJson.getInt("totalBandsAudited"))
        assertEquals(42, resolutions.length())
        assertEquals(resolutions.length(), summary.getInt("totalAuditEntries"))
        assertEquals(39, summary.getInt("foundedYearAudited"))
        assertEquals(6, summary.getInt("foundedYearCorrected"))
        assertEquals(1, summary.getInt("foundedYearOpenNoBirthYear"))
        assertEquals(22, summary.getInt("foundedYearConfirmedWithDualDateNote"))

        for (i in 0 until resolutions.length()) {
            val r = resolutions.getJSONObject(i)
            assertTrue("sourceUrls fehlen für ${r.getString("bandId")}", r.getJSONArray("sourceUrls").length() >= 1)
            assertTrue("fetchedAt fehlt für ${r.getString("bandId")}", r.getJSONArray("fetchedAt").length() >= 1)
            assertFalse("rationale fehlt für ${r.getString("bandId")}", r.getString("rationale").isBlank())
        }

        val mainBands = JSONArray(File(resolveAppFile("src/main/assets"), "bands.json").readText(Charsets.UTF_8))
        val archBands = JSONArray(File(resolveAppFile("src/archiveTest/assets"), "bands.json").readText(Charsets.UTF_8))
        val mainById = (0 until mainBands.length()).associate { i -> mainBands.getJSONObject(i).let { it.getString("bandId") to it } }
        val archById = (0 until archBands.length()).associate { i -> archBands.getJSONObject(i).let { it.getString("bandId") to it } }

        // Alle 6 korrigierten Gründungsjahre + offener Solokünstler-Fall (kein Geburtsjahr!)
        assertEquals(1997, mainById.getValue("band_coppelius").getInt("foundedYear"))
        assertEquals(1997, archById.getValue("band_coppelius").getInt("foundedYear"))
        assertEquals(2012, mainById.getValue("band_die_habenichtse").getInt("foundedYear"))
        assertEquals(2012, archById.getValue("band_die_habenichtse").getInt("foundedYear"))
        assertEquals(2007, archById.getValue("band_nachtblut").getInt("foundedYear"))
        assertEquals(1982, archById.getValue("band_sodom").getInt("foundedYear"))
        assertEquals(1977, archById.getValue("band_saxon").getInt("foundedYear"))
        assertEquals(1995, archById.getValue("band_solstafir").getInt("foundedYear"))
        assertTrue(
            "band_frog_leap darf kein Geburtsjahr als foundedYear tragen",
            !archById.getValue("band_frog_leap").has("foundedYear") || archById.getValue("band_frog_leap").isNull("foundedYear"),
        )

        // Ausdrücklich geprüfte Fälle & Besetzungs-Aktualisierungen
        assertEquals(2009, mainById.getValue("band_lord_of_the_lost").getInt("foundedYear"))
        assertEquals(1992, mainById.getValue("band_subway_to_sally").getInt("foundedYear"))
        assertEquals(2014, mainById.getValue("band_turbobier").getInt("foundedYear"))
        assertEquals(2013, archById.getValue("band_avatarium").getInt("foundedYear"))
        assertEquals(2019, mainById.getValue("band_majestica").getInt("foundedYear"))
        assertEquals(1992, mainById.getValue("band_motorjesus").getInt("foundedYear"))
        assertEquals(2003, mainById.getValue("band_korpiklaani").getInt("foundedYear"))
        assertFalse("Eisbrecher-Beschreibung darf Noel Pix nicht mehr als aktives Mitglied nennen", mainById.getValue("band_eisbrecher").getString("description").contains("Noel Pix"))
        assertTrue("Eisbrecher-Trivia muss Ausstieg Februar 2024 dokumentieren", mainById.getValue("band_eisbrecher").getString("trivia").contains("Februar 2024"))
        assertTrue("All For Metal muss Amerigo Vitiello nennen", mainById.getValue("band_all_for_metal").getString("description").contains("Amerigo Vitiello"))

        // Gezielter Nachlauf: band_rauhbein (2021 bestätigt, Projektideen 2019 & Quellen dokumentiert)
        val mainRauhbein = mainById.getValue("band_rauhbein")
        val archRauhbein = archById.getValue("band_rauhbein")
        assertEquals(2021, mainRauhbein.getInt("foundedYear"))
        assertEquals(2021, archRauhbein.getInt("foundedYear"))
        assertTrue("Rauhbein-Trivia muss Projektideen 2019 nennen", mainRauhbein.getString("trivia").contains("2019"))
        assertTrue("Rauhbein-Trivia muss Bandstart Ende 2021 nennen", mainRauhbein.getString("trivia").contains("Ende 2021"))
        val rauhbeinSourceUrls = (0 until mainRauhbein.getJSONArray("sources").length()).map {
            mainRauhbein.getJSONArray("sources").getJSONObject(it).getString("url")
        }
        assertTrue(rauhbeinSourceUrls.contains("https://www.rauhbein-foundation.de/uber-uns/"))
        assertTrue(rauhbeinSourceUrls.contains("https://perception.music/artists/rauhbein/"))
        val rauhbeinAudit = (0 until resolutions.length()).map { resolutions.getJSONObject(it) }
            .firstOrNull { it.getString("bandId") == "band_rauhbein" }
        assertNotNull("band_rauhbein muss im Konfliktregister dokumentiert sein", rauhbeinAudit)
        assertEquals(2021, rauhbeinAudit!!.getInt("decidedValue"))
        assertEquals("CONFIRMED_WITH_DUAL_DATE_NOTE", rauhbeinAudit.getString("status"))
    }

    @Test
    fun test06_signedV6EditorialPackageVerifiesMonotonicallyAfterV3V4V5AndRejectsDowngradeAndTamper() {
        val feedRoot = resolveAppFile("src/archiveTest/resources/online_test_feed")
        val v3Dir = File(feedRoot, "v3_key_rotation")
        val v4Dir = File(feedRoot, "v4_alarm_update")
        val v5Dir = File(feedRoot, "v5_band_profiles")
        val v6Dir = File(feedRoot, "v6_band_profiles_editorial")
        assertTrue("v5_band_profiles muss unverändert existieren", v5Dir.isDirectory)
        assertTrue("v6_band_profiles_editorial muss existieren", v6Dir.isDirectory)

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

        // Pfad 1: #3 -> #4 -> #5 -> #6 ohne Reset des Sicherheitsbodens
        val storeDir = tempFolder.newFolder("phase09b_v3_v4_v5_v6_store")
        val store = LocalPackageStore(storeDir, trustedKeys = trustedArchiveTestKeys, expectedChannel = "archive_test")

        val v3Res = verifyDir(v3Dir, 1, null) as VerifiedOnlinePackageResult.Valid
        assertTrue(store.stageAndActivate(v3Res, "2027-04-20T15:00:00Z") is LocalActivationResult.Activated)

        val f3 = store.readSecurityFloor()
        val v4Res = verifyDir(v4Dir, f3.highestAcceptedSequence + 1, f3) as VerifiedOnlinePackageResult.Valid
        assertTrue(store.stageAndActivate(v4Res, "2027-04-25T16:05:00Z") is LocalActivationResult.Activated)

        val f4 = store.readSecurityFloor()
        val v5Res = verifyDir(v5Dir, f4.highestAcceptedSequence + 1, f4) as VerifiedOnlinePackageResult.Valid
        assertTrue(store.stageAndActivate(v5Res, "2027-05-01T12:05:00Z") is LocalActivationResult.Activated)

        val f5 = store.readSecurityFloor()
        assertEquals(5, f5.highestAcceptedSequence)
        assertEquals(5, f5.highestAcceptedYearVersions[2027])

        val v6Verified = verifyDir(v6Dir, f5.highestAcceptedSequence + 1, f5)
        assertTrue("v6_band_profiles_editorial muss nach #5 verifizieren: $v6Verified", v6Verified is VerifiedOnlinePackageResult.Valid)
        val v6Valid = v6Verified as VerifiedOnlinePackageResult.Valid
        assertEquals(6, v6Valid.index.packageSequence)
        assertEquals("rhz-archivetest-ed25519-v5", v6Valid.index.keyId)
        assertEquals(6, v6Valid.validatedPackage.manifest.years.first { it.year == 2027 }.dataVersion)
        assertEquals(1, v6Valid.validatedPackage.manifest.years.first { it.year == 2026 }.dataVersion)
        assertEquals(1, v6Valid.validatedPackage.manifest.years.first { it.year == 2025 }.dataVersion)
        assertEquals(168, v6Valid.validatedPackage.bands.size)

        val v6ById = v6Valid.validatedPackage.bands.associateBy { it.bandId }
        assertEquals(1997, v6ById.getValue("band_coppelius").foundedYear)
        assertEquals(2007, v6ById.getValue("band_nachtblut").foundedYear)
        assertEquals(1982, v6ById.getValue("band_sodom").foundedYear)
        assertEquals(1977, v6ById.getValue("band_saxon").foundedYear)
        assertEquals(1995, v6ById.getValue("band_solstafir").foundedYear)
        assertEquals(2012, v6ById.getValue("band_die_habenichtse").foundedYear)
        assertNull(v6ById.getValue("band_frog_leap").foundedYear)

        // Aktivierung #6 & Ablehnung von Downgrade #6 -> #5
        assertTrue(store.stageAndActivate(v6Valid, "2027-05-05T12:05:00Z") is LocalActivationResult.Activated)
        val f6 = store.readSecurityFloor()
        assertEquals(6, f6.highestAcceptedSequence)
        assertEquals(6, f6.highestAcceptedYearVersions[2027])

        val downgradeToV5 = verifyDir(v5Dir, f6.highestAcceptedSequence + 1, f6)
        assertTrue("Downgrade #6 -> #5 muss abgelehnt werden", downgradeToV5 is VerifiedOnlinePackageResult.Invalid)

        // Pfad 2: Direktupdate #3 -> #6 ohne Reset
        val directStore = LocalPackageStore(tempFolder.newFolder("phase09b_v3_to_v6_direct"), trustedArchiveTestKeys, "archive_test")
        assertTrue(directStore.stageAndActivate(v3Res, "2027-04-20T15:00:00Z") is LocalActivationResult.Activated)
        val directFloor = directStore.readSecurityFloor()
        val v6Direct = verifyDir(v6Dir, directFloor.highestAcceptedSequence + 1, directFloor)
        assertTrue("Direktupdate #3 -> #6 muss gültig sein: $v6Direct", v6Direct is VerifiedOnlinePackageResult.Valid)
        assertTrue(directStore.stageAndActivate(v6Direct as VerifiedOnlinePackageResult.Valid, "2027-05-05T12:05:00Z") is LocalActivationResult.Activated)
        assertEquals(6, directStore.readSecurityFloor().highestAcceptedSequence)

        // Manipulationsschutz für v6
        val tampered = loadDirectoryBytes(v6Dir).toMutableMap()
        tampered["bands.json"] = (tampered.getValue("bands.json").toString(Charsets.UTF_8) + " ").toByteArray(Charsets.UTF_8)
        val tamperedRes = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = File(v6Dir, "package_index.json").readBytes(),
            signatureText = File(v6Dir, "package_index.json.sig").readText(Charsets.UTF_8),
            fileBytesMap = tampered,
            trustedKeys = trustedArchiveTestKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 6,
        )
        assertTrue("Manipulierte v6 bands.json muss abgelehnt werden", tamperedRes is VerifiedOnlinePackageResult.Invalid)
    }

    @Test
    fun test07_signedV7RauhbeinPackageVerifiesMonotonicallyAfterV3ToV6AndRejectsDowngradeAndTamper() {
        val feedRoot = resolveAppFile("src/archiveTest/resources/online_test_feed")
        val v3Dir = File(feedRoot, "v3_key_rotation")
        val v4Dir = File(feedRoot, "v4_alarm_update")
        val v5Dir = File(feedRoot, "v5_band_profiles")
        val v6Dir = File(feedRoot, "v6_band_profiles_editorial")
        val v7Dir = File(feedRoot, "v7_band_profiles_rauhbein")
        assertTrue("v6_band_profiles_editorial muss unverändert existieren", v6Dir.isDirectory)
        assertTrue("v7_band_profiles_rauhbein muss existieren", v7Dir.isDirectory)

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

        // Pfad 1: #3 -> #4 -> #5 -> #6 -> #7 ohne Reset des Sicherheitsbodens
        val store = LocalPackageStore(tempFolder.newFolder("phase09b_v3_to_v7_store"), trustedArchiveTestKeys, "archive_test")
        val v3Res = verifyDir(v3Dir, 1, null) as VerifiedOnlinePackageResult.Valid
        assertTrue(store.stageAndActivate(v3Res, "2027-04-20T15:00:00Z") is LocalActivationResult.Activated)

        val f3 = store.readSecurityFloor()
        val v4Res = verifyDir(v4Dir, f3.highestAcceptedSequence + 1, f3) as VerifiedOnlinePackageResult.Valid
        assertTrue(store.stageAndActivate(v4Res, "2027-04-25T16:05:00Z") is LocalActivationResult.Activated)

        val f4 = store.readSecurityFloor()
        val v5Res = verifyDir(v5Dir, f4.highestAcceptedSequence + 1, f4) as VerifiedOnlinePackageResult.Valid
        assertTrue(store.stageAndActivate(v5Res, "2027-05-01T12:05:00Z") is LocalActivationResult.Activated)

        val f5 = store.readSecurityFloor()
        val v6Res = verifyDir(v6Dir, f5.highestAcceptedSequence + 1, f5) as VerifiedOnlinePackageResult.Valid
        assertTrue(store.stageAndActivate(v6Res, "2027-05-05T12:05:00Z") is LocalActivationResult.Activated)

        val f6 = store.readSecurityFloor()
        assertEquals(6, f6.highestAcceptedSequence)
        assertEquals(6, f6.highestAcceptedYearVersions[2027])

        val v7Verified = verifyDir(v7Dir, f6.highestAcceptedSequence + 1, f6)
        assertTrue("v7_band_profiles_rauhbein muss nach #6 verifizieren: $v7Verified", v7Verified is VerifiedOnlinePackageResult.Valid)
        val v7Valid = v7Verified as VerifiedOnlinePackageResult.Valid
        assertEquals(7, v7Valid.index.packageSequence)
        assertEquals("rhz-archivetest-ed25519-v6", v7Valid.index.keyId)
        assertEquals(7, v7Valid.validatedPackage.manifest.years.first { it.year == 2027 }.dataVersion)
        assertEquals(1, v7Valid.validatedPackage.manifest.years.first { it.year == 2026 }.dataVersion)
        assertEquals(1, v7Valid.validatedPackage.manifest.years.first { it.year == 2025 }.dataVersion)
        assertEquals(168, v7Valid.validatedPackage.bands.size)

        val v7ById = v7Valid.validatedPackage.bands.associateBy { it.bandId }
        val v7Rauhbein = v7ById.getValue("band_rauhbein")
        assertEquals(2021, v7Rauhbein.foundedYear)
        assertTrue(v7Rauhbein.trivia!!.contains("2019"))
        assertTrue(v7Rauhbein.trivia.contains("Ende 2021"))
        assertTrue(v7Rauhbein.sources.any { it.url == "https://www.rauhbein-foundation.de/uber-uns/" })
        assertTrue(v7Rauhbein.sources.any { it.url == "https://perception.music/artists/rauhbein/" })
        assertEquals(1997, v7ById.getValue("band_coppelius").foundedYear)

        // Aktivierung #7 & Ablehnung von Downgrade #7 -> #6
        assertTrue(store.stageAndActivate(v7Valid, "2027-05-06T12:05:00Z") is LocalActivationResult.Activated)
        val f7 = store.readSecurityFloor()
        assertEquals(7, f7.highestAcceptedSequence)
        assertEquals(7, f7.highestAcceptedYearVersions[2027])

        val downgradeToV6 = verifyDir(v6Dir, f7.highestAcceptedSequence + 1, f7)
        assertTrue("Downgrade #7 -> #6 muss abgelehnt werden", downgradeToV6 is VerifiedOnlinePackageResult.Invalid)

        // Pfad 2: Direktupdate #3 -> #7 ohne Reset
        val directStore = LocalPackageStore(tempFolder.newFolder("phase09b_v3_to_v7_direct"), trustedArchiveTestKeys, "archive_test")
        assertTrue(directStore.stageAndActivate(v3Res, "2027-04-20T15:00:00Z") is LocalActivationResult.Activated)
        val directFloor = directStore.readSecurityFloor()
        val v7Direct = verifyDir(v7Dir, directFloor.highestAcceptedSequence + 1, directFloor)
        assertTrue("Direktupdate #3 -> #7 muss gültig sein: $v7Direct", v7Direct is VerifiedOnlinePackageResult.Valid)
        assertTrue(directStore.stageAndActivate(v7Direct as VerifiedOnlinePackageResult.Valid, "2027-05-06T12:05:00Z") is LocalActivationResult.Activated)
        assertEquals(7, directStore.readSecurityFloor().highestAcceptedSequence)

        // Manipulationsschutz für v7
        val tampered = loadDirectoryBytes(v7Dir).toMutableMap()
        tampered["bands.json"] = (tampered.getValue("bands.json").toString(Charsets.UTF_8) + " ").toByteArray(Charsets.UTF_8)
        val tamperedRes = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = File(v7Dir, "package_index.json").readBytes(),
            signatureText = File(v7Dir, "package_index.json.sig").readText(Charsets.UTF_8),
            fileBytesMap = tampered,
            trustedKeys = trustedArchiveTestKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 7,
        )
        assertTrue("Manipulierte v7 bands.json muss abgelehnt werden", tamperedRes is VerifiedOnlinePackageResult.Invalid)
    }

    private fun resolveAppFile(relativeFromApp: String): File {
        val f1 = File(relativeFromApp)
        val f2 = File("app/$relativeFromApp")
        return if (f1.exists()) f1 else f2
    }

    private fun resolveRepoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (File(dir, "docs/band_research").isDirectory) return dir
            dir = dir.parentFile
        }
        return File(".").absoluteFile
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
}

package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.*
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeNotNull
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.net.URI
import java.security.KeyPairGenerator
import java.util.Base64

/** Opt-in interoperability test. All writable inputs, reports and simulated app files are isolated. */
class Phase09GLocalUpdateChainTest {
    private val artist = "Klanglabor Testensemble"
    private val keyId = "local-09g-test-only"
    private val root = sequenceOf(File("."), File("..")).map { it.canonicalFile }
        .first { File(it, "scripts/check_rockharz_data.py").isFile }

    private fun fixture(work: File, baseline: File): File {
        val fixtures = File(work, "sources")
        File(root, "scripts/tests/fixtures/sample_change_scenario").copyRecursively(fixtures)
        val bandRows = JSONArray(File(baseline, "bands.json").readText())
        val names = (0 until bandRows.length()).map(bandRows::getJSONObject)
            .associate { it.getString("bandId") to it.getString("name") }
        val events = JSONObject(File(baseline, "json/festival_2027.json").readText()).getJSONArray("events")
        val days = (0 until events.length()).map(events::getJSONObject)
            .filter { it.getString("type") == "BAND" && it.getString("status") != "CANCELLED" }
            .groupBy({ it.getString("dayDate") }, { names.getValue(it.getString("bandId")) })
            .mapValues { it.value.toMutableList() }
        days.getValue("2027-07-07").add(artist)
        fun escape(text: String) = text.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;")
        val bandPage = JSONArray(File(fixtures, "bands.json").readText())
        val html = days.values.flatten().distinct().joinToString("\n") {
            """<div class="band_item"><a rel="band" title="${escape(it)}" href="https://www.rockharz-festival.com/test.jpg"><img alt=""></a></div>"""
        }
        bandPage.getJSONObject(0).getJSONObject("content").put("rendered", "<h3>Bands 2027</h3>$html")
        File(fixtures, "bands.json").writeText(bandPage.toString())
        val postRows = JSONArray(File(fixtures, "posts.json").readText())
        val daily = (0 until postRows.length()).map(postRows::getJSONObject).single { it.getInt("id") == 85254 }
        val dateFormat = java.time.format.DateTimeFormatter.ofPattern("EEEE, d. MMMM uuuu", java.util.Locale.GERMAN)
        val dayHtml = days.toSortedMap().entries.joinToString("\n") { (day, bands) ->
            val heading = java.time.LocalDate.parse(day).format(dateFormat)
            "<div dir=\"auto\"><strong>$heading</strong></div><div dir=\"auto\">${bands.joinToString(", ") { escape(it) }}</div>"
        }
        daily.getJSONObject("content").put("rendered", "<h3>Tagesaufteilung</h3>$dayHtml")
        File(fixtures, "posts.json").writeText(JSONArray().put(daily).toString())
        File(fixtures, "running_order_pages.json").writeText("[]")
        val signing = JSONArray(File(fixtures, "signings.json").readText())
        signing.getJSONObject(0).getJSONObject("content").put("rendered", "<h3>Autogrammstunden 2026</h3>")
        File(fixtures, "signings.json").writeText(signing.toString())
        return fixtures
    }

    @Test
    fun monitoredCandidateSignedByPythonIsAcceptedByAppOnlyWithTestTrustAndConfirmation() {
        val python = System.getenv("RHZ_09G_TEST_PYTHON")
        assumeNotNull(python)
        val parent = File(root, "build/phase09g").apply { mkdirs() }
        val work = Files.createTempDirectory(parent.toPath(), "kette-").toFile()
        println("09G local evidence: ${work.absolutePath}")
        val baseline = File(work, "baseline")
        File(root, "app/src/main/assets").copyRecursively(baseline)
        val schemas = File(root, "app/src/main/resources/schema")
        val sources = fixture(work, baseline)
        fun pythonCall(args: List<String>, extraEnv: Map<String, String> = emptyMap()) {
            val builder = ProcessBuilder(listOf(python!!) + args).directory(root).redirectErrorStream(true)
            builder.environment().apply {
                put("PYTHONPATH", File(root, "scripts").path)
                put("PYTHONUTF8", "1")
                remove("RHZ_DATA_SIGNING_PRIVATE_KEY_PEM")
                putAll(extraEnv)
            }
            val process = builder.start()
            val output = process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            assertEquals(output, 0, process.waitFor())
        }
        pythonCall(listOf("scripts/tests/release_runner_fixture.py", "catalog", work.path))
        val register = File(work, "editorial.json")
        fun decisions(entries: JSONObject) = register.writeText(
            JSONObject().put("schemaVersion", 1).put("decisions", entries).toString()
        )
        fun monitor(folder: String, published: File? = null): JSONObject {
            val out = File(work, folder)
            val args = mutableListOf("scripts/check_rockharz_data.py", "--record-provenance",
                "--baseline-dir", baseline.path, "--schema-dir", schemas.path, "--output-dir", out.path,
                "--fixture-dir", sources.path, "--editorial-file", register.path,
                "--state-file", File(work, "monitor-state.json").path, "--now", "2026-12-14T12:00:00Z")
            if (published != null) args.addAll(listOf("--published-baseline-dir", published.path))
            pythonCall(listOf("scripts/tests/release_runner_fixture.py", "monitor", work.path) + args.drop(1))
            return JSONObject(File(out, "change_report.json").readText())
        }

        decisions(JSONObject())
        val initial = monitor("initial")
        assertEquals(initial.toString(), 1, initial.getInt("changesCount"))
        val change = initial.getJSONArray("changes").getJSONObject(0)
        assertEquals("NEW_BAND", change.getString("type"))
        assertEquals("band_klanglabor_testensemble", change.getString("bandId"))
        val changeId = change.getString("changeId")
        assertEquals(listOf(changeId), initial.getJSONArray("openReviewIds").let { a ->
            (0 until a.length()).map(a::getString)
        })
        decisions(JSONObject().put(changeId, "APPROVED")) // Synthetic decision, confined to work.
        val approved = monitor("approved")
        assertEquals(0, approved.getJSONArray("openReviewIds").length())
        assertEquals(0, approved.getJSONArray("candidateBlockedBy").length())
        val candidate = File(work, "approved/candidate_package")
        fun reportedHashes(report: JSONObject): Map<String, String> {
            val hashes = report.getJSONObject("candidateChecksumsSha256")
            return hashes.keys().asSequence().associateWith(hashes::getString)
        }
        val checkedFiles = candidate.walkTopDown().filter { it.isFile }.associate {
            it.relativeTo(candidate).invariantSeparatorsPath to FestivalDataPackageValidator.computeSha256(it.readBytes())
        }
        assertEquals(changeId, approved.getJSONArray("changes").getJSONObject(0).getString("changeId"))
        assertEquals(reportedHashes(initial), reportedHashes(approved))
        assertEquals(reportedHashes(approved), checkedFiles)
        val authority = File(work, "authority")
        val key = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val publicKey = Base64.getEncoder().encodeToString(SubjectPublicKeyInfo.getInstance(key.public.encoded).publicKeyData.bytes)
        val pem = "-----BEGIN PRIVATE KEY-----\n" +
            Base64.getEncoder().encodeToString(key.private.encoded) +
            "\n-----END PRIVATE KEY-----\n"
        val reviewer = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val reviewPublic = Base64.getEncoder().encodeToString(SubjectPublicKeyInfo.getInstance(reviewer.public.encoded).publicKeyData.bytes)
        fun command(action: String) = listOf("scripts/publish_rockharz_package.py", action,
            "--release-root", authority.path, "--channel", "production")
        pythonCall(command("init") + listOf("--key-id", keyId, "--signing-public-key", publicKey,
            "--review-public-key", reviewPublic, "--editorial-file", register.path))
        val receipt = File(work, "approval.json")
        val detached = File(work, "approval.sig")
        val request = listOf("--monitor-dir", File(work, "approved").path, "--package-sequence", "2",
            "--approval-file", receipt.path)
        pythonCall(command("prepare") + request)
        val approvalSigner = java.security.Signature.getInstance("Ed25519")
        approvalSigner.initSign(reviewer.private)
        approvalSigner.update(receipt.readBytes())
        detached.writeBytes(approvalSigner.sign())
        pythonCall(command("publish") + request + listOf("--approval-signature", detached.path,
            "--private-key-env", "RHZ_EPHEMERAL_TEST_KEY"), mapOf("RHZ_EPHEMERAL_TEST_KEY" to pem))
        pythonCall(listOf("scripts/tests/release_runner_fixture.py", "host", work.path))
        val feed = File(File(work, "served-path.txt").readText(), "data")
        val trust = listOf(TrustedSigningKey(keyId, publicKey, "production", KeyStatus.ACTIVE))
        File(work, "public-test-key.txt").writeText(publicKey)
        val publicFiles = feed.walkTopDown().filter { it.isFile }.associateBy { "/data/" + it.relativeTo(feed).invariantSeparatorsPath }
        val server = ProcessBuilder(python!!, "-u", "-m", "http.server", "0", "--bind", "127.0.0.1",
            "--directory", requireNotNull(feed.parentFile).path).redirectError(File(work, "http-access.log")).start()
        val idx: ByteArray
        val signature: String
        val contents: Map<String, ByteArray>
        try {
            val greeting = server.inputStream.bufferedReader().readLine().orEmpty()
            val port = requireNotNull(Regex("port (\\d+)").find(greeting)) { greeting }.groupValues[1].toInt()
            val base = URI("http://127.0.0.1:$port/data/")
            fun download(path: String) = base.resolve(path).toURL().openConnection().apply {
                connectTimeout = 5000
                readTimeout = 5000
            }.getInputStream().use { it.readBytes() }
            idx = download("package_index.json")
            signature = download("package_index.json.sig").toString(Charsets.US_ASCII)
            val index = OnlinePackageVerifier.verifySignedIndex(idx, signature, trust, "production")
            assertTrue(index.toString(), index is SignedIndexVerificationResult.Valid)
            contents = (index as SignedIndexVerificationResult.Valid).index.files.associate { it.path to download(it.path) }
            assertEquals(contents.keys.map { "/data/$it" }.toSet() + setOf("/data/package_index.json", "/data/package_index.json.sig"), publicFiles.keys)
        } finally {
            server.destroyForcibly().waitFor()
        }
        val baselineFiles = baseline.walkTopDown().filter { it.isFile }.associate {
            it.relativeTo(baseline).invariantSeparatorsPath to it.readBytes()
        }
        val baselineHashes = baselineFiles.mapValues { FestivalDataPackageValidator.computeSha256(it.value) }
        val bundled = FestivalDataPackageValidator.validatePackageFiles(
            baselineFiles, baselineHashes.getValue("manifest.json"), baselineHashes
        ) as PackageValidationResult.Success
        val current = RepositoryResult.Success(manifest = bundled.manifest, bands = bundled.bands,
            yearDataList = bundled.yearDataList, themes = bundled.themes, changeLog = bundled.changeLog,
            registry = bundled.registry)
        val yearHashes = bundled.manifest.years.associate { it.year to baselineHashes.getValue(it.dataUrl) }
        fun verify(files: Map<String, ByteArray> = contents, channel: String = "production",
                   keys: List<TrustedSigningKey> = trust, sig: String = signature, floor: Int = 1) =
            OnlinePackageVerifier.verifyCompletePackage(idx, sig, files, keys, channel, floor, current, yearHashes)
        val verified = verify()
        assertTrue((verified as? VerifiedOnlinePackageResult.Invalid)?.errors.toString(), verified is VerifiedOnlinePackageResult.Valid)
        val valid = verified as VerifiedOnlinePackageResult.Valid
        assertEquals(2, valid.index.packageSequence)
        assertTrue(verify(keys = listOf(TrustedSigningKey("other-test-key", publicKey, "production", KeyStatus.ACTIVE))) is VerifiedOnlinePackageResult.Invalid)
        assertTrue(verify(keys = emptyList()) is VerifiedOnlinePackageResult.Invalid)
        assertTrue(verify(channel = "archive_test") is VerifiedOnlinePackageResult.Invalid)
        assertTrue(verify(sig = Base64.getEncoder().encodeToString(ByteArray(64))) is VerifiedOnlinePackageResult.Invalid)
        assertTrue(verify(floor = 3) is VerifiedOnlinePackageResult.Invalid)
        assertTrue(verify(files = contents - "bands.json") is VerifiedOnlinePackageResult.Invalid)
        assertTrue(verify(files = contents + ("bands.json" to baselineFiles.getValue("bands.json"))) is VerifiedOnlinePackageResult.Invalid)
        val altered = contents.getValue("bands.json").clone().also { it[0] = (it[0].toInt() xor 1).toByte() }
        assertTrue(verify(files = contents + ("bands.json" to altered)) is VerifiedOnlinePackageResult.Invalid)
        val storeRoot = File(work, "offline-store")
        val store = LocalPackageStore(storeRoot, trust, "production")
        assertNull(store.loadActiveOrFallbackPackage())
        val hash = FestivalDataPackageValidator.computeSha256(idx)
        assertTrue(store.stageAndActivate(valid, expectedConfirmedIndexSha256 = "0".repeat(64)) is LocalActivationResult.Failed)
        assertNull(store.loadActiveOrFallbackPackage())
        assertTrue(store.stageAndActivate(valid, currentBaseline = current, currentYearFileHashes = yearHashes, expectedConfirmedIndexSha256 = hash) is LocalActivationResult.Activated)
        val offline = LocalPackageStore(storeRoot, trust, "production").loadActiveOrFallbackPackage()!!
        assertEquals(2, offline.index.packageSequence)
        assertFalse(offline.usedFallbackPackage)
        assertEquals(hash, offline.indexSha256)
        assertEquals(0, offline.repositoryResult.bands.single { it.bandId == "band_klanglabor_testensemble" }.images.size)
        assertTrue(OnlinePackageVerifier.verifySameSequenceMatchesActiveContent(valid.index, idx, offline.indexBytes,
            offline.index.files.associate { it.path to it.sha256 },
            offline.index.files.associate { it.path to it.sizeBytes }, offline.index.years.associate { it.year to it.dataVersion },
            offline.index.latestYear).isEmpty())
        // Simulate an aged offline installation without changing the host clock or waiting days.
        val oldTimestamp = System.currentTimeMillis() - java.time.Duration.ofDays(30).toMillis()
        storeRoot.walkBottomUp().filter { it.isFile }.forEach { assertTrue(it.setLastModified(oldTimestamp)) }
        repeat(3) {
            val reopened = LocalPackageStore(storeRoot, trust, "production").loadActiveOrFallbackPackage()!!
            assertEquals(2, reopened.index.packageSequence)
            assertEquals(hash, reopened.indexSha256)
        }
        val repeat = monitor("repeat", feed)
        assertEquals("NO_CHANGES", repeat.getJSONObject("status").getString("lastResult"))
        assertEquals(0, repeat.getInt("changesCount"))
        assertFalse(File(work, "repeat/candidate_package").exists())
    }
}

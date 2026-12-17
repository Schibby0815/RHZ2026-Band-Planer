package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.*
import java.io.File
import java.net.URI
import java.nio.file.Files
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeNotNull
import org.junit.Test

/** Loopback response bodies. Exercises the app's signature verifier and media reuse, without a device. */
class Phase09GTimeTransferTest {
    @Test
    fun measureVerifiedScheduleUpdates() {
        val python = System.getenv("RHZ_09G_TEST_PYTHON")
        assumeNotNull(python)
        val root = sequenceOf(File("."), File("..")).map { it.canonicalFile }
            .first { File(it, "scripts/tests/time_transfer_fixture.py").isFile }
        val parent = File(root, "build/phase09g").apply { mkdirs() }
        val work = Files.createTempDirectory(parent.toPath(), "zeitabruf-").toFile()
        val producer = ProcessBuilder(python!!, "scripts/tests/time_transfer_fixture.py", work.path)
            .directory(root).redirectErrorStream(true).start()
        val output = producer.inputStream.bufferedReader().use { it.readText() }
        assertEquals(output, 0, producer.waitFor())
        val trust = listOf(TrustedSigningKey("rhz-5a-local-fixture", File(work, "public.txt").readText(),
            "archive_test", KeyStatus.ACTIVE))
        val server = ProcessBuilder(python, "-u", "-m", "http.server", "0", "--bind", "127.0.0.1",
            "--directory", File(work, "feeds").path).redirectError(File(work, "http-access.log")).start()
        val results = JSONObject()
        try {
            val greeting = server.inputStream.bufferedReader().readLine().orEmpty()
            val port = requireNotNull(Regex("port (\\d+)").find(greeting)) { greeting }.groupValues[1].toInt()
            fun measure(label: String, feed: String, warm: Boolean, currentIndex: ByteArray? = null): ByteArray {
                val responses = JSONObject()
                val started = System.nanoTime()
                fun fetch(path: String): ByteArray {
                    val connection = URI("http://127.0.0.1:$port/$feed/$path").toURL().openConnection()
                    connection.connectTimeout = 5000
                    connection.readTimeout = 5000
                    return connection.getInputStream().use { it.readBytes() }.also { responses.put(path, it.size) }
                }
                val bytes = fetch("package_index.json")
                val signature = fetch("package_index.json.sig").toString(Charsets.US_ASCII)
                val verification = OnlinePackageVerifier.verifySignedIndex(bytes, signature, trust, "archive_test", 15)
                assertTrue(verification.toString(), verification is SignedIndexVerificationResult.Valid)
                val index = (verification as SignedIndexVerificationResult.Valid).index
                var reused = 0
                if (currentIndex != null) {
                    assertArrayEquals(currentIndex, bytes)
                } else for (binding in index.files) {
                    val local = OnlineUpdateManager.tryReuseVerifiedLocalMediaFromSources(binding,
                        bundledAssetReader = { path -> File(work, "baseline/$path").takeIf { warm && it.isFile }?.readBytes() })
                    if (local != null) reused++
                    val payload = local ?: fetch(binding.path)
                    assertEquals(binding.sizeBytes, payload.size.toLong())
                    assertEquals(binding.sha256, FestivalDataPackageValidator.computeSha256(payload))
                }
                val total = responses.keys().asSequence().sumOf { responses.getLong(it) }
                results.put(label, JSONObject().put("bytes", total).put("requests", responses.length())
                    .put("reusedImages", reused).put("millis", (System.nanoTime()-started)/1_000_000)
                    .put("responseBodies", responses))
                return bytes
            }
            val first = measure("cold", "one", false)
            measure("one", "one", true)
            measure("several", "several", true)
            measure("image", "image", true)
            measure("unchanged", "one", true, first)
            assertEquals(42, results.getJSONObject("one").getInt("reusedImages"))
            assertEquals(42, results.getJSONObject("several").getInt("reusedImages"))
            assertEquals(41, results.getJSONObject("image").getInt("reusedImages"))
            assertEquals(2, results.getJSONObject("unchanged").getInt("requests"))
            assertEquals(8_240_574L, results.getJSONObject("cold").getLong("bytes") - results.getJSONObject("one").getLong("bytes"))
            File(work, "transfer.json").writeText(results.toString(2))
            println("Lokaler Abrufbericht: ${work.resolve("transfer.json")}")
        } finally {
            server.destroyForcibly().waitFor()
        }
    }
}

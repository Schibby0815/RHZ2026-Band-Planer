package com.rhz2026bandplaner.generator

import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.PackageValidationResult
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExplicitAssetGenerationTask {

    @Test
    fun executeExplicitAssetGeneration() {
        val isExplicitlyAllowed = System.getProperty("rhz.enable.asset.generation") == "true"
        val triggerFile = File("build/tmp/trigger_asset_generation.txt")
        if (!isExplicitlyAllowed || !triggerFile.exists()) {
            println("Skipping explicit asset generation because system property 'rhz.enable.asset.generation=true' or trigger file is missing.")
            return
        }

        // Trigger vor der Generierung zuverlässig verbrauchen
        triggerFile.delete()

        val pkg = FestivalDataPackageGenerator.generatePackageFiles()

        val manifestSha = pkg.checksums["manifest.json"]!!
        val validationResult = FestivalDataPackageValidator.validatePackageFiles(
            fileMap = pkg.files,
            expectedManifestSha256 = manifestSha,
            expectedPackageChecksums = pkg.checksums
        )

        assertTrue("Generiertes Paket muss 100% valide sein", validationResult is PackageValidationResult.Success)

        val assetsDir = File("src/main/assets")
        FestivalDataPackageGenerator.writePackageToAssetsDir(assetsDir)

        println("=== GENERATED CHECKSUMS ===")
        println("EXPECTED_MANIFEST_SHA256 = \"$manifestSha\"")
        for ((relPath, sha) in pkg.checksums) {
            println("\"$relPath\" to \"$sha\",")
        }
    }
}

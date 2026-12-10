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
        val triggerFile = listOf(
            File("src/test/resources/trigger_asset_generation.txt"),
            File("app/src/test/resources/trigger_asset_generation.txt"),
            File("trigger_asset_generation.txt"),
            File("app/trigger_asset_generation.txt"),
            File("../trigger_asset_generation.txt"),
            File("build/tmp/trigger_asset_generation.txt"),
            File("../build/tmp/trigger_asset_generation.txt"),
            File("app/build/tmp/trigger_asset_generation.txt"),
            File("../app/build/tmp/trigger_asset_generation.txt")
        ).find { it.exists() }

        if (!isExplicitlyAllowed && triggerFile == null) {
            println("Skipping explicit asset generation because neither system property 'rhz.enable.asset.generation=true' nor trigger file is present.")
            return
        }

        if (isExplicitlyAllowed && triggerFile == null) {
            throw IllegalStateException("Asset-Generierung wurde per System-Property '-Drhz.enable.asset.generation=true' angefordert, aber die Triggerdatei 'trigger_asset_generation.txt' wurde auf der Festplatte nicht gefunden!")
        }

        if (triggerFile != null && !isExplicitlyAllowed) {
            throw IllegalStateException("Triggerdatei 'trigger_asset_generation.txt' ist vorhanden, aber die System-Property '-Drhz.enable.asset.generation=true' fehlt im Gradle-Testprozess!")
        }

        checkNotNull(triggerFile)
        if (!triggerFile.delete()) {
            throw IllegalStateException("Löschen der Triggerdatei '${triggerFile.absolutePath}' fehlgeschlagen. Generierung wird abgebrochen.")
        }

        val pkg = FestivalDataPackageGenerator.generatePackageFiles()

        val manifestSha = pkg.checksums["manifest.json"]!!
        val validationResult = FestivalDataPackageValidator.validatePackageFiles(
            fileMap = pkg.files,
            expectedManifestSha256 = manifestSha,
            expectedPackageChecksums = pkg.checksums
        )

        assertTrue("Generiertes Paket muss 100% valide sein", validationResult is PackageValidationResult.Success)

        val assetsDir = listOf(
            File("src/main/assets"),
            File("app/src/main/assets")
        ).find { it.exists() } ?: File("src/main/assets")

        FestivalDataPackageGenerator.writePackageToAssetsDir(assetsDir)

        System.err.println("=== GENERATED MAIN CHECKSUMS ===")
        System.err.println("EXPECTED_MANIFEST_SHA256 = \"$manifestSha\"")
        for ((relPath, sha) in pkg.checksums) {
            System.err.println("\"$relPath\" to \"$sha\",")
        }
    }
}

package com.rhz2026bandplaner.data

import android.content.Context
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

sealed class RepositoryResult {
    data class Success(
        val manifest: FestivalManifest,
        val bands: List<Band>,
        val yearDataList: List<Pair<FestivalYearData, List<FestivalEvent>>>,
        val themes: List<ThemePreset>,
        val changeLog: List<ChangeLogEntry>,
        val registry: CentralIdRegistry,
        val warnings: List<String> = emptyList(),
    ) : RepositoryResult()

    data class Error(
        val errors: List<String>,
        val warnings: List<String> = emptyList(),
    ) : RepositoryResult()
}

/**
 * Lokales Datenrepository zum sicheren Laden des gebündelten JSON-Festivaldatenpakets aus den Android-Assets.
 *
 * Sicherheits- & Architekturprinzipien:
 * - Benutzt beim Laden AUSSCHLIESSLICH fest hinterlegte Soll-Prüfsummen ([expectedManifestSha256], [expectedPackageChecksums]).
 * - Keine automatische Neuberechnung der Soll-Prüfsummen während des Ladevorgangs.
 * - Strikte UTF-8-Dekodierung ohne stillschweigende Ersatzzeichen.
 * - Strikte Limits für Dateigrößen (max 10 MB pro Datei, 50 MB Gesamt, 100 Dateien).
 * - Prüfung von `manifest.json` VOR dem JSON-Parsing.
 * - Atomare Bereitstellung: Entweder ein zu 100 % valides Gesamtpaket ([RepositoryResult.Success]) oder Fehlermeldungen ([RepositoryResult.Error]).
 * - Kein teilgültiger Datenbestand, keine Veränderung von Nutzerdaten bei Fehlern.
 * - Kein Netzwerkzugriff, keine Bilddownloads, keine externen Datenpakete.
 */
class AssetFestivalRepository(
    private val assetStreamProvider: (String) -> InputStream?,
    private val expectedManifestSha256: String = BundledPackageChecksums.EXPECTED_MANIFEST_SHA256,
    private val expectedPackageChecksums: Map<String, String> = BundledPackageChecksums.EXPECTED_CHECKSUMS,
) {
    constructor(context: Context) : this(
        assetStreamProvider = { path ->
            try {
                context.assets.open(path)
            } catch (_: Exception) {
                null
            }
        }
    )

    fun loadBundledPackage(): RepositoryResult {
        val fileMap = mutableMapOf<String, ByteArray>()
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        var totalSize = 0L

        fun readAssetBytes(path: String, isRequired: Boolean): ByteArray? {
            if (path.contains("..") || path.startsWith("/") || path.startsWith("\\") || path.contains(":")) {
                errors.add("Unzulässiger Dateipfad in den Assets: '$path'")
                return null
            }

            val stream = assetStreamProvider(path)
            if (stream == null) {
                if (isRequired) {
                    errors.add("Verpflichtende Paketdatei '$path' fehlt in den Android-Assets.")
                }
                return null
            }

            val bytes = try {
                stream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var read: Int
                    var fileSize = 0L
                    while (input.read(buffer).also { read = it } != -1) {
                        fileSize += read
                        if (fileSize > FestivalDataPackageValidator.MAX_FILE_SIZE_BYTES) {
                            errors.add("Datei '$path' überschreitet das Einzeldateilimit von 10 MB ($fileSize Bytes).")
                            return null
                        }
                        totalSize += read
                        if (totalSize > FestivalDataPackageValidator.MAX_TOTAL_PACKAGE_SIZE_BYTES) {
                            val maxMb = FestivalDataPackageValidator.MAX_TOTAL_PACKAGE_SIZE_BYTES / (1024L * 1024L)
                            errors.add("Gesamtgröße des Datenpakets überschreitet das Limit von $maxMb MB ($totalSize Bytes).")
                            return null
                        }
                        out.write(buffer, 0, read)
                    }
                    out.toByteArray()
                }
            } catch (e: Exception) {
                errors.add("Fehler beim Lesen von '$path' aus den Assets: ${e.message}")
                return null
            }

            if (bytes.isEmpty()) {
                errors.add("Datei '$path' in den Assets ist leer.")
                return null
            }

            val isMedia = MediaValidator.isAllowedBinaryMediaPath(path)
            val currentMediaCount = fileMap.keys.count { MediaValidator.isAllowedBinaryMediaPath(it) }
            val currentCoreCount = fileMap.size - currentMediaCount
            if (isMedia && currentMediaCount + 1 > FestivalDataPackageValidator.MAX_MEDIA_FILES_PER_PACKAGE) {
                errors.add("Maximale Medien-Dateianzahl im Paket (${FestivalDataPackageValidator.MAX_MEDIA_FILES_PER_PACKAGE}) überschritten.")
                return null
            }
            if (!isMedia && currentCoreCount + 1 > FestivalDataPackageValidator.MAX_CORE_PACKAGE_FILE_COUNT) {
                errors.add("Maximale Kern-Dateianzahl im Paket (${FestivalDataPackageValidator.MAX_CORE_PACKAGE_FILE_COUNT}) überschritten.")
                return null
            }
            if (fileMap.size + 1 > FestivalDataPackageValidator.MAX_PACKAGE_FILE_COUNT) {
                errors.add("Maximale Dateianzahl im Paket (${FestivalDataPackageValidator.MAX_PACKAGE_FILE_COUNT}) überschritten.")
                return null
            }

            return bytes
        }

        fun decodeStrictUtf8(bytes: ByteArray, fileName: String): String? {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            return try {
                val text = decoder.decode(ByteBuffer.wrap(bytes)).toString()
                if (text.isBlank()) {
                    errors.add("Datei '$fileName' ist leer oder enthält nur Leerzeichen.")
                    null
                } else {
                    text
                }
            } catch (e: CharacterCodingException) {
                errors.add("Datei '$fileName' enthält ungültige UTF-8-Sequenzen: ${e.message}")
                null
            }
        }

        // 1. Lade 'manifest.json'
        val manifestBytes = readAssetBytes("manifest.json", isRequired = true)
        if (manifestBytes == null) {
            return RepositoryResult.Error(errors, warnings)
        }

        // 2. Unabhängige Integritätsprüfung von 'manifest.json' gegen fest hinterlegte Soll-Prüfsumme VOR dem Parsing!
        val actualManifestSha = FestivalDataPackageValidator.computeSha256(manifestBytes)
        if (!actualManifestSha.equals(expectedManifestSha256, ignoreCase = true)) {
            errors.add("Abweichende SHA-256-Prüfsumme für 'manifest.json': Erwartet '$expectedManifestSha256', berechnet '$actualManifestSha'")
            return RepositoryResult.Error(errors, warnings)
        }
        fileMap["manifest.json"] = manifestBytes

        // 3. Strikte UTF-8-Dekodierung des Manifests
        val manifestText = decodeStrictUtf8(manifestBytes, "manifest.json")
            ?: return RepositoryResult.Error(errors, warnings)

        // 4. Manifest-Parsing
        val manifest = try {
            JsonDataParserValidator.parseStrictManifest(manifestText)
        } catch (e: Exception) {
            errors.add("Manifest-Parsing (manifest.json) fehlgeschlagen: ${e.message}")
            return RepositoryResult.Error(errors, warnings)
        }

        // 5. Lade verbleibende Paketdateien
        val sharedFiles = listOf("bands.json", "themes.json", "id_registry.json", "changelog.json")
        for (f in sharedFiles) {
            val b = readAssetBytes(f, isRequired = true)
            if (b != null) fileMap[f] = b
        }

        for (yearEntry in manifest.years) {
            val dataUrl = yearEntry.dataUrl
            val b = readAssetBytes(dataUrl, isRequired = true)
            if (b != null) fileMap[dataUrl] = b
        }

        // Lade deklarierte gebündelte Bandbilder (`band_images/*`) aus den Assets
        val expectedMediaPaths = expectedPackageChecksums.keys
            .filter { MediaValidator.isAllowedBinaryMediaPath(it) }
            .sorted()
        for (mediaPath in expectedMediaPaths) {
            val b = readAssetBytes(mediaPath, isRequired = true)
            if (b != null) fileMap[mediaPath] = b
        }

        if (errors.isNotEmpty()) {
            return RepositoryResult.Error(errors, warnings)
        }

        // 6. Strikte Paket- & Schema-Validierung über den Paketvalidator mit den hinterlegten Soll-Prüfsummen
        val validationResult = FestivalDataPackageValidator.validatePackageFiles(
            fileMap = fileMap,
            expectedManifestSha256 = expectedManifestSha256,
            expectedPackageChecksums = expectedPackageChecksums
        )

        return when (validationResult) {
            is PackageValidationResult.Success -> RepositoryResult.Success(
                manifest = validationResult.manifest,
                bands = validationResult.bands,
                yearDataList = validationResult.yearDataList,
                themes = validationResult.themes,
                changeLog = validationResult.changeLog,
                registry = validationResult.registry,
                warnings = validationResult.warnings
            )
            is PackageValidationResult.Error -> RepositoryResult.Error(
                errors = errors + validationResult.errors,
                warnings = warnings + validationResult.warnings
            )
        }
    }
}

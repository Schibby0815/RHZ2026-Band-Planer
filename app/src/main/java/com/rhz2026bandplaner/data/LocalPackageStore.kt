package com.rhz2026bandplaner.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.util.UUID

data class ActiveLocalPackageState(
    val activeDirName: String,
    val activeSequence: Int,
    val activatedAtUtc: String,
    val activeIndexSha256: String? = null,
    val previousDirName: String? = null,
    val previousSequence: Int? = null,
    val previousActivatedAtUtc: String? = null,
    val previousIndexSha256: String? = null,
    val isFallbackActive: Boolean = false,
    val fallbackReason: String? = null,
    val alarmSyncPending: Boolean = false,
    val alarmSyncTargetKey: String? = null,
    val alarmSyncCompletedAtUtc: String? = null,
    val alarmSyncLastError: String? = null,
)

data class LoadedLocalOnlinePackage(
    val repositoryResult: RepositoryResult.Success,
    val index: SignedPackageIndex,
    val indexBytes: ByteArray,
    val indexSha256: String,
    val activatedAtUtc: String,
    val usedFallbackPackage: Boolean = false,
    val fallbackReason: String? = null,
    val alarmSyncPending: Boolean = false,
    val alarmSyncTargetKey: String? = null,
)

sealed class LocalActivationResult {
    data class Activated(
        val state: ActiveLocalPackageState,
        val index: SignedPackageIndex,
        val indexSha256: String,
        val securityFloor: PackageSecurityFloor,
        val securityFloorPersisted: Boolean = true,
        val securityFloorWarning: String? = null,
    ) : LocalActivationResult()

    data class Failed(
        val errors: List<String>,
    ) : LocalActivationResult()
}

/**
 * Atomarer lokaler Paketspeicher mit Staging-Bereich, Verifikation vor Aktivierung,
 * dauerhafter Rollback-Sicherheitsgrenze ([PackageSecurityFloor]) und Rückfall-Sicherung.
 *
 * Sicherheits- & Robustheitsprinzipien:
 * - Downloads/Dateien werden zuerst vollständig in `staging/` abgelegt und per `fd.sync()` geschrieben.
 * - Erst nach vollständiger erneuter Prüfung direkt von der Festplatte wird das Paket unter `packages/`
 *   abgelegt und der Zeiger `active_state.json` atomar ausgetauscht.
 * - Die höchste akzeptierte `packageSequence`, der zugehörige Index-Hash, Dateibindungen und
 *   Jahresdatenversionen werden dauerhaft und monoton in `security_floor.json` (und optional als
 *   SharedPreferences-Backup) gespeichert und bei lokalem Rückfall NIEMALS zurückgesetzt.
 * - Das letzte gültige Paket (`previousDirName`) bleibt als Rückfallmöglichkeit erhalten.
 * - Bei Abbruch während der Aktivierung oder beschädigtem aktivem Paket greift automatisch der Rückfall
 *   (vorheriges gültiges Paket -> gebündelte App-Assets) bei unveränderter Sicherheitsgrenze.
 * - Vollständig offline-fähig.
 */
class LocalPackageStore(
    private val rootDir: File,
    private val trustedKeys: List<TrustedSigningKey> = OnlineUpdateEnvironment.trustedKeys,
    private val expectedChannel: String = OnlineUpdateEnvironment.expectedChannel,
    private val backupPrefs: SharedPreferences? = null,
) {
    constructor(context: Context) : this(
        rootDir = File(context.filesDir, "online_data_packages"),
        trustedKeys = OnlineUpdateEnvironment.trustedKeys,
        expectedChannel = OnlineUpdateEnvironment.expectedChannel,
        backupPrefs = context.getSharedPreferences(BACKUP_PREFS_NAME, Context.MODE_PRIVATE),
    )

    private val stagingRootDir: File get() = File(rootDir, "staging")
    private val packagesRootDir: File get() = File(rootDir, "packages")
    private val mediaBlobsDir: File get() = File(rootDir, "media_blobs")
    private val activeStateFile: File get() = File(rootDir, "active_state.json")
    private val securityFloorFile: File get() = File(rootDir, "security_floor.json")

    companion object {
        private val storeLock = Any()
        private const val INDEX_FILE = "package_index.json"
        private const val SIG_FILE = "package_index.json.sig"
        private const val BACKUP_PREFS_NAME = "rockharz_online_update_prefs"
        private val HEX64_REGEX = Regex("^[a-fA-F0-9]{64}$")
        const val KEY_SECURITY_FLOOR_BACKUP_JSON = "package_security_floor_backup_json"

        fun buildAlarmSyncTargetKey(sequence: Int, indexSha256: String, isFallback: Boolean = false): String {
            val prefix = if (isFallback) "fallback" else "pkg"
            return "$prefix:seq=$sequence|sha=${indexSha256.lowercase()}"
        }
    }

    /**
     * Aktualisiert dauerhaft den Alarmabgleich-Status des aktuell aktiven Pakets,
     * sofern [targetKey] noch mit dem aktiven Stand übereinstimmt.
     */
    fun markAlarmSyncResult(
        targetKey: String,
        success: Boolean,
        completedAtUtc: String? = null,
        errorMessage: String? = null,
    ): Boolean = synchronized(storeLock) {
        val current = readActiveStateLocked() ?: return@synchronized false
        val expectedKey = current.alarmSyncTargetKey
            ?: current.activeIndexSha256?.let { buildAlarmSyncTargetKey(current.activeSequence, it, current.isFallbackActive) }
        if (expectedKey != null && expectedKey != targetKey) {
            return@synchronized false
        }
        val updated = current.copy(
            alarmSyncPending = !success,
            alarmSyncTargetKey = targetKey,
            alarmSyncCompletedAtUtc = if (success) (completedAtUtc ?: Instant.now().toString()) else current.alarmSyncCompletedAtUtc,
            alarmSyncLastError = if (success) null else errorMessage,
        )
        return@synchronized try {
            writeActiveStateAtomicLocked(updated)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun readActiveState(): ActiveLocalPackageState? = synchronized(storeLock) {
        readActiveStateLocked()
    }

    /**
     * Löst sicher eine binäre Medien-Datei (`band_images/...`) aus dem aktuell aktiven
     * signierten Online-Paket auf (zuerst direkt im Paketordner für Abwärtskompatibilität,
     * danach über den inhaltsadressierten `media_blobs/<sha256>.blob`-Speicher; kein Path-Traversal, keine Symlinks).
     */
    fun resolveActivePackageMediaFile(relativePath: String): File? = synchronized(storeLock) {
        if (!MediaValidator.isAllowedBinaryMediaPath(relativePath)) return@synchronized null
        val state = readActiveStateLocked() ?: return@synchronized null
        val activeDir = File(packagesRootDir, state.activeDirName)
        if (!activeDir.isDirectory || Files.isSymbolicLink(activeDir.toPath())) return@synchronized null

        // 1. Direkte Paketdatei (Abwärtskompatibilität mit älteren lokalen Paketen #1–#10)
        val inlineTarget = File(activeDir, relativePath)
        if (inlineTarget.isFile && !Files.isSymbolicLink(inlineTarget.toPath())) {
            val safeInline = try {
                val baseCanonical = activeDir.canonicalFile.toPath()
                val targetCanonical = inlineTarget.canonicalFile.toPath()
                if (targetCanonical.startsWith(baseCanonical)) inlineTarget else null
            } catch (_: Exception) {
                null
            }
            if (safeInline != null) return@synchronized safeInline
        }

        // 2. Inhaltsadressierter, deduplizierter Blob über signierten package_index.json
        val index = parseIndexInDirLocked(activeDir) ?: return@synchronized null
        val binding = index.files.firstOrNull { it.path == relativePath } ?: return@synchronized null
        return@synchronized resolveSafeMediaBlobFileLocked(binding.sha256)
    }

    /**
     * Liest bereits lokal vorhandene, verifizierte Binärdaten für eine Bilddatei anhand
     * ihres erwarteten SHA-256-Hashes (ohne erneuten Netzwerkabruf bei Paketupdates).
     */
    fun readVerifiedMediaBlobBySha256(
        expectedSha256: String,
        expectedSizeBytes: Long,
        relativePath: String,
    ): ByteArray? = synchronized(storeLock) {
        val cleanSha = expectedSha256.trim().lowercase()
        if (!HEX64_REGEX.matches(cleanSha)) return@synchronized null
        if (!MediaValidator.isAllowedBinaryMediaPath(relativePath)) return@synchronized null
        if (expectedSizeBytes <= 0L || expectedSizeBytes > ImageCacheManager.MAX_SINGLE_FILE_BYTES) return@synchronized null

        // 1. Direktzugriff über inhaltsadressierten media_blobs-Pool
        val blobFile = resolveSafeMediaBlobFileLocked(cleanSha)
        if (blobFile != null) {
            val bytes = readAndVerifyMediaFileBytes(blobFile, cleanSha, expectedSizeBytes, relativePath)
            if (bytes != null) return@synchronized bytes
        }

        // 2. Abwärtskompatibler Fallback: Inline-Datei in aktivem/vorherigem Paketordner
        val state = readActiveStateLocked() ?: return@synchronized null
        for (dirName in listOfNotNull(state.activeDirName, state.previousDirName)) {
            val pkgDir = File(packagesRootDir, dirName)
            if (!pkgDir.isDirectory || Files.isSymbolicLink(pkgDir.toPath())) continue
            val index = parseIndexInDirLocked(pkgDir) ?: continue
            val matchingBinding = index.files.firstOrNull {
                MediaValidator.isAllowedBinaryMediaPath(it.path) &&
                    it.sha256.equals(cleanSha, ignoreCase = true) &&
                    it.sizeBytes == expectedSizeBytes
            } ?: continue
            val inlineFile = File(pkgDir, matchingBinding.path)
            if (!inlineFile.isFile || Files.isSymbolicLink(inlineFile.toPath())) continue
            val inDir = try {
                inlineFile.canonicalFile.toPath().startsWith(pkgDir.canonicalFile.toPath())
            } catch (_: Exception) {
                false
            }
            if (!inDir) continue
            val bytes = readAndVerifyMediaFileBytes(inlineFile, cleanSha, expectedSizeBytes, relativePath)
            if (bytes != null) return@synchronized bytes
        }

        null
    }

    fun mediaBlobCount(): Int = synchronized(storeLock) {
        if (!mediaBlobsDir.isDirectory) return@synchronized 0
        mediaBlobsDir.listFiles()?.count { it.isFile && it.name.endsWith(".blob") } ?: 0
    }

    fun totalMediaBlobBytes(): Long = synchronized(storeLock) {
        if (!mediaBlobsDir.isDirectory) return@synchronized 0L
        mediaBlobsDir.listFiles()?.filter { it.isFile && it.name.endsWith(".blob") }?.sumOf { it.length() } ?: 0L
    }

    /**
     * Liest die dauerhafte, monoton steigende Sicherheitsgrenze aus `security_floor.json`,
     * dem SharedPreferences-Backup und `active_state.json` (stets das Maximum).
     */
    fun readSecurityFloor(): PackageSecurityFloor = synchronized(storeLock) {
        readSecurityFloorLocked()
    }

    private fun readActiveStateLocked(): ActiveLocalPackageState? {
        if (!activeStateFile.isFile || Files.isSymbolicLink(activeStateFile.toPath())) return null
        return try {
            val text = activeStateFile.readText(Charsets.UTF_8)
            val obj = JSONObject(text)
            val activeDir = obj.optString("activeDirName", "")
            val activeSeq = obj.optInt("activeSequence", 0)
            val activatedAt = obj.optString("activatedAtUtc", "")
            if (activeDir.isBlank() || activeSeq < 1 || activatedAt.isBlank() || !isSafeDirName(activeDir)) {
                return null
            }
            val activeIndexSha = if (obj.has("activeIndexSha256") && !obj.isNull("activeIndexSha256")) {
                obj.optString("activeIndexSha256", "").takeIf { it.isNotBlank() }
            } else null
            val prevDir = if (obj.has("previousDirName") && !obj.isNull("previousDirName")) {
                obj.optString("previousDirName", "").takeIf { it.isNotBlank() && isSafeDirName(it) }
            } else null
            val prevSeq = if (obj.has("previousSequence") && !obj.isNull("previousSequence")) {
                obj.optInt("previousSequence", 0).takeIf { it >= 1 }
            } else null
            val prevAt = if (obj.has("previousActivatedAtUtc") && !obj.isNull("previousActivatedAtUtc")) {
                obj.optString("previousActivatedAtUtc", "").takeIf { it.isNotBlank() }
            } else null
            val prevIndexSha = if (obj.has("previousIndexSha256") && !obj.isNull("previousIndexSha256")) {
                obj.optString("previousIndexSha256", "").takeIf { it.isNotBlank() }
            } else null
            val isFallback = obj.optBoolean("isFallbackActive", false)
            val fallbackReason = if (obj.has("fallbackReason") && !obj.isNull("fallbackReason")) {
                obj.optString("fallbackReason", "").takeIf { it.isNotBlank() }
            } else null
            val alarmSyncPending = obj.optBoolean("alarmSyncPending", false)
            val alarmSyncTargetKey = if (obj.has("alarmSyncTargetKey") && !obj.isNull("alarmSyncTargetKey")) {
                obj.optString("alarmSyncTargetKey", "").takeIf { it.isNotBlank() }
            } else null
            val alarmSyncCompletedAt = if (obj.has("alarmSyncCompletedAtUtc") && !obj.isNull("alarmSyncCompletedAtUtc")) {
                obj.optString("alarmSyncCompletedAtUtc", "").takeIf { it.isNotBlank() }
            } else null
            val alarmSyncLastError = if (obj.has("alarmSyncLastError") && !obj.isNull("alarmSyncLastError")) {
                obj.optString("alarmSyncLastError", "").takeIf { it.isNotBlank() }
            } else null

            ActiveLocalPackageState(
                activeDirName = activeDir,
                activeSequence = activeSeq,
                activatedAtUtc = activatedAt,
                activeIndexSha256 = activeIndexSha,
                previousDirName = prevDir,
                previousSequence = prevSeq,
                previousActivatedAtUtc = prevAt,
                previousIndexSha256 = prevIndexSha,
                isFallbackActive = isFallback,
                fallbackReason = fallbackReason,
                alarmSyncPending = alarmSyncPending,
                alarmSyncTargetKey = alarmSyncTargetKey,
                alarmSyncCompletedAtUtc = alarmSyncCompletedAt,
                alarmSyncLastError = alarmSyncLastError,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun readSecurityFloorLocked(): PackageSecurityFloor {
        val fromFile = readFloorFromFileLocked()
        val fromPrefs = readFloorFromPrefsLocked()
        val fromState = readActiveStateLocked()?.let { st ->
            PackageSecurityFloor(
                highestAcceptedSequence = st.activeSequence,
                highestAcceptedIndexSha256 = st.activeIndexSha256,
                updatedAtUtc = st.activatedAtUtc,
            )
        }

        var merged = PackageSecurityFloor(highestAcceptedSequence = 1)
        if (fromFile != null) merged = mergeFloorsMonotonically(merged, fromFile)
        if (fromPrefs != null) merged = mergeFloorsMonotonically(merged, fromPrefs)
        if (fromState != null) merged = mergeFloorsMonotonically(merged, fromState)
        return merged
    }

    private fun readFloorFromFileLocked(): PackageSecurityFloor? {
        if (!securityFloorFile.isFile || Files.isSymbolicLink(securityFloorFile.toPath())) return null
        return try {
            parseSecurityFloorJson(securityFloorFile.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    private fun readFloorFromPrefsLocked(): PackageSecurityFloor? {
        val raw = try {
            backupPrefs?.getString(KEY_SECURITY_FLOOR_BACKUP_JSON, null)
        } catch (_: Exception) {
            null
        } ?: return null
        return parseSecurityFloorJson(raw)
    }

    private fun parseSecurityFloorJson(raw: String): PackageSecurityFloor? {
        return try {
            val obj = JSONObject(raw)
            val seq = obj.optInt("highestAcceptedSequence", 0)
            if (seq < 1) return null
            val idxSha = if (obj.has("highestAcceptedIndexSha256") && !obj.isNull("highestAcceptedIndexSha256")) {
                obj.optString("highestAcceptedIndexSha256", "").takeIf { it.isNotBlank() }
            } else null
            val bindings = mutableMapOf<String, String>()
            val bindingsObj = obj.optJSONObject("highestAcceptedFileBindings")
            if (bindingsObj != null) {
                val keys = bindingsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = bindingsObj.optString(k, "")
                    if (k.isNotBlank() && v.isNotBlank()) {
                        bindings[k] = v.lowercase()
                    }
                }
            }
            val yearVersions = mutableMapOf<Int, Int>()
            val yearsObj = obj.optJSONObject("highestAcceptedYearVersions")
            if (yearsObj != null) {
                val keys = yearsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val yr = k.toIntOrNull()
                    val ver = yearsObj.optInt(k, 0)
                    if (yr != null && ver >= 1) {
                        yearVersions[yr] = ver
                    }
                }
            }
            val latestYr = if (obj.has("highestAcceptedLatestYear") && !obj.isNull("highestAcceptedLatestYear")) {
                obj.optInt("highestAcceptedLatestYear", 0).takeIf { it >= 2000 }
            } else null
            val updatedAt = if (obj.has("updatedAtUtc") && !obj.isNull("updatedAtUtc")) {
                obj.optString("updatedAtUtc", "").takeIf { it.isNotBlank() }
            } else null

            PackageSecurityFloor(
                highestAcceptedSequence = seq,
                highestAcceptedIndexSha256 = idxSha,
                highestAcceptedFileBindings = bindings,
                highestAcceptedYearVersions = yearVersions,
                highestAcceptedLatestYear = latestYr,
                updatedAtUtc = updatedAt,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun serializeSecurityFloorJson(floor: PackageSecurityFloor): String {
        return JSONObject().apply {
            put("highestAcceptedSequence", floor.highestAcceptedSequence)
            if (floor.highestAcceptedIndexSha256 != null) {
                put("highestAcceptedIndexSha256", floor.highestAcceptedIndexSha256)
            }
            if (floor.highestAcceptedFileBindings.isNotEmpty()) {
                val bObj = JSONObject()
                for ((k, v) in floor.highestAcceptedFileBindings.toSortedMap()) {
                    bObj.put(k, v.lowercase())
                }
                put("highestAcceptedFileBindings", bObj)
            }
            if (floor.highestAcceptedYearVersions.isNotEmpty()) {
                val yObj = JSONObject()
                for ((yr, ver) in floor.highestAcceptedYearVersions.toSortedMap()) {
                    yObj.put(yr.toString(), ver)
                }
                put("highestAcceptedYearVersions", yObj)
            }
            if (floor.highestAcceptedLatestYear != null) {
                put("highestAcceptedLatestYear", floor.highestAcceptedLatestYear)
            }
            if (floor.updatedAtUtc != null) {
                put("updatedAtUtc", floor.updatedAtUtc)
            }
        }.toString(2) + "\n"
    }

    private fun mergeFloorsMonotonically(
        a: PackageSecurityFloor,
        b: PackageSecurityFloor,
    ): PackageSecurityFloor {
        val mergedYears = mutableMapOf<Int, Int>()
        for ((yr, ver) in a.highestAcceptedYearVersions) {
            mergedYears[yr] = maxOf(mergedYears[yr] ?: 0, ver)
        }
        for ((yr, ver) in b.highestAcceptedYearVersions) {
            mergedYears[yr] = maxOf(mergedYears[yr] ?: 0, ver)
        }
        val mergedLatestYear = listOfNotNull(a.highestAcceptedLatestYear, b.highestAcceptedLatestYear).maxOrNull()

        return when {
            b.highestAcceptedSequence > a.highestAcceptedSequence -> PackageSecurityFloor(
                highestAcceptedSequence = b.highestAcceptedSequence,
                highestAcceptedIndexSha256 = b.highestAcceptedIndexSha256,
                highestAcceptedFileBindings = b.highestAcceptedFileBindings,
                highestAcceptedYearVersions = mergedYears,
                highestAcceptedLatestYear = mergedLatestYear,
                updatedAtUtc = b.updatedAtUtc ?: a.updatedAtUtc,
            )
            a.highestAcceptedSequence > b.highestAcceptedSequence -> PackageSecurityFloor(
                highestAcceptedSequence = a.highestAcceptedSequence,
                highestAcceptedIndexSha256 = a.highestAcceptedIndexSha256,
                highestAcceptedFileBindings = a.highestAcceptedFileBindings,
                highestAcceptedYearVersions = mergedYears,
                highestAcceptedLatestYear = mergedLatestYear,
                updatedAtUtc = a.updatedAtUtc ?: b.updatedAtUtc,
            )
            else -> PackageSecurityFloor(
                highestAcceptedSequence = a.highestAcceptedSequence,
                highestAcceptedIndexSha256 = a.highestAcceptedIndexSha256 ?: b.highestAcceptedIndexSha256,
                highestAcceptedFileBindings = if (a.highestAcceptedFileBindings.isNotEmpty()) {
                    a.highestAcceptedFileBindings
                } else {
                    b.highestAcceptedFileBindings
                },
                highestAcceptedYearVersions = mergedYears,
                highestAcceptedLatestYear = mergedLatestYear,
                updatedAtUtc = a.updatedAtUtc ?: b.updatedAtUtc,
            )
        }
    }

    private fun writeSecurityFloorAtomicLocked(candidateFloor: PackageSecurityFloor): PackageSecurityFloor {
        val existing = readSecurityFloorLocked()
        val monotonic = mergeFloorsMonotonically(existing, candidateFloor)
        rootDir.mkdirs()
        val payload = serializeSecurityFloorJson(monotonic)
        val tmpFile = File(rootDir, "security_floor.json.tmp")
        writeBytesWithSync(tmpFile, payload.toByteArray(Charsets.UTF_8))

        try {
            Files.move(
                tmpFile.toPath(),
                securityFloorFile.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
        } catch (_: Exception) {
            Files.move(
                tmpFile.toPath(),
                securityFloorFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        }

        try {
            backupPrefs?.edit()?.putString(KEY_SECURITY_FLOOR_BACKUP_JSON, payload)?.commit()
        } catch (_: Exception) {
            // security_floor.json ist bereits atomar mit fsync gesichert
        }

        return monotonic
    }

    private fun writeActiveStateAtomicLocked(state: ActiveLocalPackageState) {
        rootDir.mkdirs()
        val payload = JSONObject().apply {
            put("activeDirName", state.activeDirName)
            put("activeSequence", state.activeSequence)
            put("activatedAtUtc", state.activatedAtUtc)
            if (state.activeIndexSha256 != null) put("activeIndexSha256", state.activeIndexSha256)
            if (state.previousDirName != null) put("previousDirName", state.previousDirName)
            if (state.previousSequence != null) put("previousSequence", state.previousSequence)
            if (state.previousActivatedAtUtc != null) put("previousActivatedAtUtc", state.previousActivatedAtUtc)
            if (state.previousIndexSha256 != null) put("previousIndexSha256", state.previousIndexSha256)
            put("isFallbackActive", state.isFallbackActive)
            if (state.fallbackReason != null) put("fallbackReason", state.fallbackReason)
            put("alarmSyncPending", state.alarmSyncPending)
            if (state.alarmSyncTargetKey != null) put("alarmSyncTargetKey", state.alarmSyncTargetKey)
            if (state.alarmSyncCompletedAtUtc != null) put("alarmSyncCompletedAtUtc", state.alarmSyncCompletedAtUtc)
            if (state.alarmSyncLastError != null) put("alarmSyncLastError", state.alarmSyncLastError)
        }.toString(2) + "\n"

        val tmpFile = File(rootDir, "active_state.json.tmp")
        writeBytesWithSync(tmpFile, payload.toByteArray(Charsets.UTF_8))

        try {
            Files.move(
                tmpFile.toPath(),
                activeStateFile.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
        } catch (_: Exception) {
            Files.move(
                tmpFile.toPath(),
                activeStateFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        }
    }

    /**
     * Lädt das aktive lokal übernommene Datenpaket inkl. vollständiger Signatur- und Integritätsprüfung.
     * Falls das aktive Paket fehlt oder beschädigt ist, wird automatisch auf das vorherige gültige Paket
     * zurückgefallen (und falls auch das fehlt, liefert die Methode `null` für den Rückfall auf die
     * gebündelten App-Assets).
     *
     * WICHTIG: Ein lokaler Rückfall setzt die dauerhafte Sicherheitsgrenze ([securityFloorFile]) NIEMALS zurück!
     */
    fun loadActiveOrFallbackPackage(): LoadedLocalOnlinePackage? = synchronized(storeLock) {
        val state = readActiveStateLocked() ?: return@synchronized null

        val activeDir = File(packagesRootDir, state.activeDirName)
        val activeLoaded = verifyDirectoryFromDisk(activeDir, minSequence = 1, securityFloor = null)
        if (activeLoaded != null) {
            val activeSha = FestivalDataPackageValidator.computeSha256(activeLoaded.indexBytes)
            val fileFloor = readFloorFromFileLocked()
            val needsFloorRepair = fileFloor == null ||
                fileFloor.highestAcceptedSequence < activeLoaded.index.packageSequence ||
                (fileFloor.highestAcceptedSequence == activeLoaded.index.packageSequence &&
                    (fileFloor.highestAcceptedFileBindings.isEmpty() || fileFloor.highestAcceptedYearVersions.isEmpty()))
            // Rekonstruiert & repariert security_floor.json konsistent nach einem Abbruch zwischen
            // active_state.json und security_floor.json
            if (needsFloorRepair && activeLoaded.index.packageSequence >= 1) {
                try {
                    writeSecurityFloorAtomicLocked(
                        buildFloorFromVerified(activeLoaded, activeSha, state.activatedAtUtc)
                    )
                } catch (_: Exception) {
                    // Best-effort floor repair; in-memory floor bleibt über readSecurityFloorLocked() konsistent
                }
            }
            val effectiveTargetKey = state.alarmSyncTargetKey
                ?: buildAlarmSyncTargetKey(activeLoaded.index.packageSequence, activeSha, state.isFallbackActive)
            return@synchronized LoadedLocalOnlinePackage(
                repositoryResult = toRepositorySuccess(activeLoaded.validatedPackage),
                index = activeLoaded.index,
                indexBytes = activeLoaded.indexBytes,
                indexSha256 = activeSha,
                activatedAtUtc = state.activatedAtUtc,
                usedFallbackPackage = state.isFallbackActive,
                fallbackReason = state.fallbackReason,
                alarmSyncPending = state.alarmSyncPending,
                alarmSyncTargetKey = effectiveTargetKey,
            )
        }

        // Aktives Paket ist beschädigt/unvollständig: Sicherheitsgrenze VOR Rückfall absichern!
        val preservedFloor = readSecurityFloorLocked()
        if (preservedFloor.highestAcceptedSequence > 1) {
            try {
                writeSecurityFloorAtomicLocked(preservedFloor)
            } catch (_: Exception) {
                // Best-effort
            }
        }

        // Automatischer Rückfall auf letztes gültiges Paket (ohne die Sicherheitsgrenze zu senken!)
        val prevDirName = state.previousDirName
        if (prevDirName != null) {
            val prevDir = File(packagesRootDir, prevDirName)
            val prevLoaded = verifyDirectoryFromDisk(prevDir, minSequence = 1, securityFloor = null)
            if (prevLoaded != null) {
                val prevSha = FestivalDataPackageValidator.computeSha256(prevLoaded.indexBytes)
                val reason = "Lokaler Rückfall aktiv: Verwende vorheriges gültiges Paket #${prevLoaded.index.packageSequence} (Paket #${state.activeSequence} war beschädigt oder unvollständig)."
                val fallbackTargetKey = buildAlarmSyncTargetKey(prevLoaded.index.packageSequence, prevSha, isFallback = true)
                val restoredState = ActiveLocalPackageState(
                    activeDirName = prevDirName,
                    activeSequence = prevLoaded.index.packageSequence,
                    activatedAtUtc = state.previousActivatedAtUtc ?: state.activatedAtUtc,
                    activeIndexSha256 = prevSha,
                    previousDirName = null,
                    previousSequence = null,
                    previousActivatedAtUtc = null,
                    previousIndexSha256 = null,
                    isFallbackActive = true,
                    fallbackReason = reason,
                    alarmSyncPending = true,
                    alarmSyncTargetKey = fallbackTargetKey,
                    alarmSyncCompletedAtUtc = null,
                    alarmSyncLastError = null,
                )
                try {
                    writeActiveStateAtomicLocked(restoredState)
                } catch (_: Exception) {
                    // Best-effort pointer repair
                }
                return@synchronized LoadedLocalOnlinePackage(
                    repositoryResult = toRepositorySuccess(prevLoaded.validatedPackage),
                    index = prevLoaded.index,
                    indexBytes = prevLoaded.indexBytes,
                    indexSha256 = prevSha,
                    activatedAtUtc = restoredState.activatedAtUtc,
                    usedFallbackPackage = true,
                    fallbackReason = reason,
                    alarmSyncPending = true,
                    alarmSyncTargetKey = fallbackTargetKey,
                )
            }
        }

        // Kein gültiges lokales Rückfallpaket mehr vorhanden -> sicherer Rückfall auf gebündelte App-Assets!
        // Defekte active_state.json entfernen, damit readStatusInfo ehrlich den App-Basisstand anzeigt,
        // während security_floor.json die Sicherheitsgrenze dauerhaft aufrechterhält.
        try {
            if (activeStateFile.exists()) {
                activeStateFile.delete()
            }
        } catch (_: Exception) {
            // Best-effort cleanup
        }

        null
    }

    /**
     * Schreibt ein geprüftes Datenpaket zuerst in einen separaten Staging-Ordner, prüft es direkt
     * von der Festplatte erneut gegen [PackageSecurityFloor] und den bestätigten Index-Hash,
     * und aktiviert es erst danach atomar.
     *
     * @param expectedConfirmedIndexSha256 Optionaler SHA-256 des vom Nutzer bestätigten `package_index.json`.
     * @param onBeforePointerCommit Optionaler Test-Hook zum Simulieren eines Abbruchs während der Aktivierung.
     */
    fun stageAndActivate(
        verified: VerifiedOnlinePackageResult.Valid,
        activatedAtUtc: String = Instant.now().toString(),
        currentBaseline: RepositoryResult.Success? = null,
        currentYearFileHashes: Map<Int, String> = emptyMap(),
        expectedConfirmedIndexSha256: String? = null,
        onBeforePointerCommit: (() -> Unit)? = null,
        onBeforeSecurityFloorWrite: (() -> Unit)? = null,
    ): LocalActivationResult = synchronized(storeLock) {
        rootDir.mkdirs()
        stagingRootDir.mkdirs()
        packagesRootDir.mkdirs()

        val actualIndexSha = FestivalDataPackageValidator.computeSha256(verified.indexBytes)
        if (expectedConfirmedIndexSha256 != null &&
            !actualIndexSha.equals(expectedConfirmedIndexSha256, ignoreCase = true)
        ) {
            return@synchronized LocalActivationResult.Failed(
                listOf("Sicherheitsabbruch: Zu aktivierendes Paket weicht vom vom Nutzer bestätigten Paket ab.")
            )
        }

        val prevState = readActiveStateLocked()
        val securityFloor = readSecurityFloorLocked()
        val effectiveMinSeq = maxOf(prevState?.activeSequence ?: 1, securityFloor.highestAcceptedSequence)

        val floorIndexCheck = OnlinePackageVerifier.verifySignedIndex(
            indexBytes = verified.indexBytes,
            signatureText = verified.signatureText,
            trustedKeys = trustedKeys,
            expectedChannel = expectedChannel,
            minPackageSequence = effectiveMinSeq,
            securityFloor = securityFloor,
        )
        if (floorIndexCheck is SignedIndexVerificationResult.Invalid) {
            return@synchronized LocalActivationResult.Failed(floorIndexCheck.errors)
        }

        val stageDir = File(stagingRootDir, "stage_${UUID.randomUUID()}")
        val targetDirName = "pkg_seq${verified.index.packageSequence}_${UUID.randomUUID().toString().take(8)}"
        val targetDir = File(packagesRootDir, targetDirName)
        var activeStateCommitted = false
        var committedState: ActiveLocalPackageState? = null
        var committedDiskVerification: VerifiedOnlinePackageResult.Valid? = null
        var committedDiskIndexSha: String? = null

        try {
            stageDir.mkdirs()

            // 1. Kerndateien sicher mit fsync in den isolierten Staging-Bereich schreiben;
            //    binäre Bandbilder inhaltsadressiert & dedupliziert in `media_blobs/<sha256>.blob` ablegen.
            writeBytesWithSync(File(stageDir, INDEX_FILE), verified.indexBytes)
            writeBytesWithSync(File(stageDir, SIG_FILE), verified.signatureText.toByteArray(Charsets.UTF_8))
            val boundByPath = verified.index.files.associateBy { it.path }
            for ((relPath, bytes) in verified.fileBytesMap) {
                if (!SignedPackageIndexParser.isSafePackageRelativePath(relPath)) {
                    throw IllegalArgumentException("Unzulässiger Dateipfad im Staging: '$relPath'")
                }
                if (MediaValidator.isAllowedBinaryMediaPath(relPath)) {
                    val expectedBinding = boundByPath[relPath]
                        ?: throw IllegalArgumentException("Ungebundene Bilddatei im Staging: '$relPath'")
                    writeMediaBlobAtomicLocked(expectedBinding.sha256, bytes, relPath)
                } else {
                    val outFile = File(stageDir, relPath)
                    if (!outFile.canonicalPath.startsWith(stageDir.canonicalPath)) {
                        throw SecurityException("Path-Traversal im Staging blockiert: '$relPath'")
                    }
                    outFile.parentFile?.mkdirs()
                    writeBytesWithSync(outFile, bytes)
                }
            }

            // 2. Vollständige erneute Prüfung direkt aus dem Staging-Verzeichnis inkl. Sicherheitsgrenze
            val diskVerification = verifyDirectoryFromDisk(
                packageDir = stageDir,
                minSequence = effectiveMinSeq,
                securityFloor = securityFloor,
                currentBaseline = currentBaseline,
                currentYearFileHashes = currentYearFileHashes,
            ) ?: return@synchronized LocalActivationResult.Failed(
                listOf("Festplatten-Verifikation im Staging-Bereich fehlgeschlagen; bestehender Stand bleibt unverändert.")
            )

            val diskIndexSha = FestivalDataPackageValidator.computeSha256(diskVerification.indexBytes)
            if (!diskIndexSha.equals(actualIndexSha, ignoreCase = true)) {
                return@synchronized LocalActivationResult.Failed(
                    listOf("Integritätsfehler im Staging: Gelesener Paketindex weicht vom bestätigten Paket ab.")
                )
            }

            // 3. Staging-Ordner in unveränderlichen Paketordner verschieben
            try {
                Files.move(stageDir.toPath(), targetDir.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Exception) {
                if (!stageDir.renameTo(targetDir)) {
                    throw IllegalStateException("Verschieben des geprüften Pakets nach '$targetDirName' fehlgeschlagen.")
                }
            }

            // 4. Optionaler Hook zum Testen eines Abbruchs genau vor dem atomaren Zeigerwechsel
            onBeforePointerCommit?.invoke()

            // 5. Atomarer Zeigerwechsel inkl. dauerhafter Kennzeichnung des ausstehenden Alarmabgleichs
            val keepPrevious = prevState != null &&
                prevState.activeDirName != targetDirName &&
                File(packagesRootDir, prevState.activeDirName).isDirectory
            val syncTargetKey = buildAlarmSyncTargetKey(diskVerification.index.packageSequence, diskIndexSha, isFallback = false)
            val newState = ActiveLocalPackageState(
                activeDirName = targetDirName,
                activeSequence = diskVerification.index.packageSequence,
                activatedAtUtc = activatedAtUtc,
                activeIndexSha256 = diskIndexSha,
                previousDirName = if (keepPrevious) prevState.activeDirName else null,
                previousSequence = if (keepPrevious) prevState.activeSequence else null,
                previousActivatedAtUtc = if (keepPrevious) prevState.activatedAtUtc else null,
                previousIndexSha256 = if (keepPrevious) prevState.activeIndexSha256 else null,
                isFallbackActive = false,
                fallbackReason = null,
                alarmSyncPending = true,
                alarmSyncTargetKey = syncTargetKey,
                alarmSyncCompletedAtUtc = null,
                alarmSyncLastError = null,
            )
            writeActiveStateAtomicLocked(newState)
            activeStateCommitted = true
            committedState = newState
            committedDiskVerification = diskVerification
            committedDiskIndexSha = diskIndexSha

            // 6. Dauerhafte, monoton steigende Sicherheitsgrenze atomar fortschreiben.
            //    WICHTIG (Phase-09-Korrektur): active_state.json ist bereits atomar committet.
            //    Ein Fehler beim Schreiben von security_floor.json darf dieses bereits aktivierte Paket
            //    NIEMALS fälschlich als fehlgeschlagen/unverändert melden oder löschen!
            val candidateFloor = buildFloorFromVerified(diskVerification, diskIndexSha, activatedAtUtc)
            var floorPersisted = true
            var floorWarning: String? = null
            val effectiveFloor = try {
                onBeforeSecurityFloorWrite?.invoke()
                writeSecurityFloorAtomicLocked(candidateFloor)
            } catch (floorEx: Exception) {
                floorPersisted = false
                floorWarning = "Sicherheitsgrenze konnte nach Aktivierung nicht sofort geschrieben werden und wird beim nächsten Laden automatisch rekonstruiert: ${floorEx.message ?: floorEx.javaClass.simpleName}"
                val mergedFallbackFloor = mergeFloorsMonotonically(readSecurityFloorLocked(), candidateFloor)
                // Best-effort Backup in SharedPreferences sichern
                try {
                    backupPrefs?.edit()?.putString(
                        KEY_SECURITY_FLOOR_BACKUP_JSON,
                        serializeSecurityFloorJson(mergedFallbackFloor),
                    )?.commit()
                } catch (_: Exception) {
                    // Beim nächsten Start aus active_state.json + validiertem Paketordner rekonstruierbar
                }
                mergedFallbackFloor
            }

            // 7. Alte veraltete Pakete aufräumen (aktiv + 1 Rückfallpaket bleiben erhalten)
            try {
                cleanupObsoleteDirectoriesLocked(
                    keepPackageNames = setOfNotNull(newState.activeDirName, newState.previousDirName)
                )
            } catch (_: Exception) {
                // Aufräumfehler nach erfolgreicher Aktivierung sind unkritisch
            }

            LocalActivationResult.Activated(
                state = newState,
                index = diskVerification.index,
                indexSha256 = diskIndexSha,
                securityFloor = effectiveFloor,
                securityFloorPersisted = floorPersisted,
                securityFloorWarning = floorWarning,
            )
        } catch (e: Exception) {
            if (activeStateCommitted && committedState != null && committedDiskVerification != null && committedDiskIndexSha != null) {
                val mergedFloor = mergeFloorsMonotonically(
                    readSecurityFloorLocked(),
                    buildFloorFromVerified(committedDiskVerification, committedDiskIndexSha, activatedAtUtc),
                )
                return@synchronized LocalActivationResult.Activated(
                    state = committedState,
                    index = committedDiskVerification.index,
                    indexSha256 = committedDiskIndexSha,
                    securityFloor = mergedFloor,
                    securityFloorPersisted = false,
                    securityFloorWarning = "Paket wurde aktiviert; Nachbearbeitung wird beim nächsten Start fortgesetzt: ${e.message ?: e.javaClass.simpleName}",
                )
            }
            // Vor dem Zeigerwechsel bleiben active_state.json und security_floor.json unberührt!
            stageDir.deleteRecursively()
            if (readActiveStateLocked()?.activeDirName != targetDirName) {
                targetDir.deleteRecursively()
            }
            LocalActivationResult.Failed(
                listOf("Lokale Paketaktivierung abgebrochen (bisheriger Bestand geschützt): ${e.message ?: e.javaClass.simpleName}")
            )
        }
    }

    /**
     * Löscht lokal gespeicherte Online-Testpakete (ausschließlich für Reset im RHZ Archiv-Test).
     */
    fun clearAllLocalPackages() = synchronized(storeLock) {
        if (rootDir.exists()) {
            rootDir.deleteRecursively()
        }
        try {
            backupPrefs?.edit()?.remove(KEY_SECURITY_FLOOR_BACKUP_JSON)?.commit()
        } catch (_: Exception) {
            // Ignore
        }
    }

    private fun buildFloorFromVerified(
        verified: VerifiedOnlinePackageResult.Valid,
        indexSha256: String,
        updatedAtUtc: String,
    ): PackageSecurityFloor {
        return PackageSecurityFloor(
            highestAcceptedSequence = verified.index.packageSequence,
            highestAcceptedIndexSha256 = indexSha256,
            highestAcceptedFileBindings = verified.index.files.associate { it.path to it.sha256.lowercase() },
            highestAcceptedYearVersions = verified.index.years.associate { it.year to it.dataVersion },
            highestAcceptedLatestYear = verified.index.latestYear,
            updatedAtUtc = updatedAtUtc,
        )
    }

    private fun verifyDirectoryFromDisk(
        packageDir: File,
        minSequence: Int,
        securityFloor: PackageSecurityFloor? = null,
        currentBaseline: RepositoryResult.Success? = null,
        currentYearFileHashes: Map<Int, String> = emptyMap(),
    ): VerifiedOnlinePackageResult.Valid? {
        if (!packageDir.isDirectory || Files.isSymbolicLink(packageDir.toPath())) return null
        val indexFile = File(packageDir, INDEX_FILE)
        val sigFile = File(packageDir, SIG_FILE)
        if (!indexFile.isFile || !sigFile.isFile) return null
        if (Files.isSymbolicLink(indexFile.toPath()) || Files.isSymbolicLink(sigFile.toPath())) return null

        val indexBytes = try {
            if (indexFile.length() > SafeOnlineHttpClient.MAX_INDEX_BYTES) return null
            indexFile.readBytes()
        } catch (_: Exception) {
            return null
        }

        val sigText = try {
            if (sigFile.length() > SafeOnlineHttpClient.MAX_SIGNATURE_BYTES) return null
            sigFile.readText(Charsets.UTF_8)
        } catch (_: Exception) {
            return null
        }

        val (parsedIndex, parseErrors) = try {
            val (decodedIdx, utf8Err) = OnlinePackageVerifier.decodeStrictUtf8(indexBytes, INDEX_FILE)
            if (utf8Err != null || decodedIdx == null) return null
            SignedPackageIndexParser.parseStrict(decodedIdx)
        } catch (_: Exception) {
            return null
        }
        if (parseErrors.isNotEmpty() || parsedIndex == null) return null

        val baseCanonical = packageDir.canonicalFile.toPath()
        val fileBytesMap = mutableMapOf<String, ByteArray>()
        var totalSize = 0L
        var coreFileCount = 0
        var mediaFileCount = 0

        try {
            val allFiles = packageDir.walkTopDown().onEnter { dir ->
                !Files.isSymbolicLink(dir.toPath()) && Files.isDirectory(dir.toPath(), LinkOption.NOFOLLOW_LINKS)
            }.filter { it.isFile }.toList()

            for (file in allFiles) {
                val p = file.toPath()
                if (Files.isSymbolicLink(p) || !Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)) return null
                if (!file.canonicalFile.toPath().startsWith(baseCanonical)) return null

                val rel = packageDir.toPath().relativize(p).toString().replace("\\", "/")
                if (rel == INDEX_FILE || rel == SIG_FILE) continue
                if (!SignedPackageIndexParser.isSafePackageRelativePath(rel)) return null

                val len = file.length()
                if (len <= 0L || len > FestivalDataPackageValidator.MAX_FILE_SIZE_BYTES) return null
                if (MediaValidator.isAllowedBinaryMediaPath(rel)) {
                    mediaFileCount++
                    if (mediaFileCount > FestivalDataPackageValidator.MAX_MEDIA_FILES_PER_PACKAGE) return null
                    if (len > ImageCacheManager.MAX_SINGLE_FILE_BYTES) return null
                } else {
                    coreFileCount++
                    if (coreFileCount > FestivalDataPackageValidator.MAX_CORE_PACKAGE_FILE_COUNT) return null
                }
                totalSize += len
                if (totalSize > FestivalDataPackageValidator.MAX_TOTAL_PACKAGE_SIZE_BYTES) return null
                if (fileBytesMap.size + 1 > FestivalDataPackageValidator.MAX_PACKAGE_FILE_COUNT) return null

                fileBytesMap[rel] = file.readBytes()
            }

            // Deduplizierte Medien-Blobs für alle noch nicht inline geladenen `band_images/`-Bindings nachladen
            for (binding in parsedIndex.files) {
                if (!MediaValidator.isAllowedBinaryMediaPath(binding.path)) continue
                if (fileBytesMap.containsKey(binding.path)) continue
                val blobFile = resolveSafeMediaBlobFileLocked(binding.sha256) ?: return null
                val len = blobFile.length()
                if (len <= 0L || len != binding.sizeBytes || len > ImageCacheManager.MAX_SINGLE_FILE_BYTES) return null
                mediaFileCount++
                if (mediaFileCount > FestivalDataPackageValidator.MAX_MEDIA_FILES_PER_PACKAGE) return null
                totalSize += len
                if (totalSize > FestivalDataPackageValidator.MAX_TOTAL_PACKAGE_SIZE_BYTES) return null
                if (fileBytesMap.size + 1 > FestivalDataPackageValidator.MAX_PACKAGE_FILE_COUNT) return null

                fileBytesMap[binding.path] = blobFile.readBytes()
            }
        } catch (_: Exception) {
            return null
        }

        val verification = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = indexBytes,
            signatureText = sigText,
            fileBytesMap = fileBytesMap,
            trustedKeys = trustedKeys,
            expectedChannel = expectedChannel,
            minPackageSequence = minSequence,
            currentBaseline = currentBaseline,
            currentYearFileHashes = currentYearFileHashes,
            securityFloor = securityFloor,
        )

        return verification as? VerifiedOnlinePackageResult.Valid
    }

    private fun parseIndexInDirLocked(packageDir: File): SignedPackageIndex? {
        val indexFile = File(packageDir, INDEX_FILE)
        if (!indexFile.isFile || Files.isSymbolicLink(indexFile.toPath())) return null
        if (indexFile.length() <= 0L || indexFile.length() > SafeOnlineHttpClient.MAX_INDEX_BYTES) return null
        return try {
            val bytes = indexFile.readBytes()
            val (decoded, utf8Err) = OnlinePackageVerifier.decodeStrictUtf8(bytes, INDEX_FILE)
            if (utf8Err != null || decoded == null) return null
            val (parsed, errs) = SignedPackageIndexParser.parseStrict(decoded)
            if (errs.isEmpty()) parsed else null
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveSafeMediaBlobFileLocked(sha256: String): File? {
        val clean = sha256.trim().lowercase()
        if (!HEX64_REGEX.matches(clean)) return null
        if (!mediaBlobsDir.isDirectory || Files.isSymbolicLink(mediaBlobsDir.toPath())) return null
        val candidate = File(mediaBlobsDir, "$clean.blob")
        val p = candidate.toPath()
        if (!candidate.isFile || Files.isSymbolicLink(p) || !Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)) {
            return null
        }
        return try {
            val baseCanonical = mediaBlobsDir.canonicalFile.toPath()
            val candCanonical = candidate.canonicalFile.toPath()
            if (candCanonical.startsWith(baseCanonical)) candidate else null
        } catch (_: Exception) {
            null
        }
    }

    private fun readAndVerifyMediaFileBytes(
        file: File,
        expectedSha256: String,
        expectedSizeBytes: Long,
        relativePath: String,
    ): ByteArray? {
        return try {
            if (file.length() != expectedSizeBytes) return null
            val bytes = file.readBytes()
            if (bytes.size.toLong() != expectedSizeBytes) return null
            if (!MediaValidator.isValidImageMagicBytes(bytes, relativePath)) return null
            val actualSha = FestivalDataPackageValidator.computeSha256(bytes)
            if (actualSha.equals(expectedSha256, ignoreCase = true)) bytes else null
        } catch (_: Exception) {
            null
        }
    }

    private fun writeMediaBlobAtomicLocked(expectedSha256: String, bytes: ByteArray, relPath: String) {
        val cleanSha = expectedSha256.trim().lowercase()
        if (!HEX64_REGEX.matches(cleanSha)) {
            throw IllegalArgumentException("Ungültiger SHA-256 für Medien-Blob '$relPath'.")
        }
        if (bytes.isEmpty() || bytes.size.toLong() > ImageCacheManager.MAX_SINGLE_FILE_BYTES) {
            throw IllegalArgumentException("Medien-Blob '$relPath' überschreitet das 2-MB-Limit.")
        }
        if (!MediaValidator.isValidImageMagicBytes(bytes, relPath)) {
            throw IllegalArgumentException("Medien-Blob '$relPath' enthält ungültige Bild-Header.")
        }
        val actualSha = FestivalDataPackageValidator.computeSha256(bytes)
        if (!actualSha.equals(cleanSha, ignoreCase = true)) {
            throw SecurityException("SHA-256-Abweichung beim Schreiben von Medien-Blob '$relPath'.")
        }

        mediaBlobsDir.mkdirs()
        if (Files.isSymbolicLink(mediaBlobsDir.toPath())) {
            throw SecurityException("Symbolischer Link als media_blobs-Verzeichnis blockiert.")
        }
        val targetFile = File(mediaBlobsDir, "$cleanSha.blob")
        if (targetFile.isFile && !Files.isSymbolicLink(targetFile.toPath())) {
            val existing = readAndVerifyMediaFileBytes(targetFile, cleanSha, bytes.size.toLong(), relPath)
            if (existing != null) return // Bereits unverändert & verifiziert vorhanden -> 0 redundante Schreibvorgänge!
        }

        val tmpFile = File(mediaBlobsDir, "$cleanSha.${UUID.randomUUID().toString().take(8)}.tmp")
        try {
            writeBytesWithSync(tmpFile, bytes)
            try {
                Files.move(
                    tmpFile.toPath(),
                    targetFile.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: Exception) {
                Files.move(
                    tmpFile.toPath(),
                    targetFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } catch (e: Exception) {
            tmpFile.delete()
            throw e
        }
    }

    private fun cleanupObsoleteDirectoriesLocked(keepPackageNames: Set<String>) {
        stagingRootDir.listFiles()?.forEach { it.deleteRecursively() }
        packagesRootDir.listFiles()?.forEach { child ->
            if (child.name !in keepPackageNames) {
                child.deleteRecursively()
            }
        }
        cleanupUnreferencedMediaBlobsLocked(keepPackageNames)
    }

    private fun cleanupUnreferencedMediaBlobsLocked(keepPackageNames: Set<String>) {
        if (!mediaBlobsDir.isDirectory || Files.isSymbolicLink(mediaBlobsDir.toPath())) return
        val referencedShas = mutableSetOf<String>()
        for (dirName in keepPackageNames) {
            val pkgDir = File(packagesRootDir, dirName)
            val idx = parseIndexInDirLocked(pkgDir) ?: continue
            for (binding in idx.files) {
                if (MediaValidator.isAllowedBinaryMediaPath(binding.path)) {
                    referencedShas.add(binding.sha256.lowercase())
                }
            }
        }
        mediaBlobsDir.listFiles()?.forEach { f ->
            if (f.name.endsWith(".tmp")) {
                f.delete()
            } else if (f.isFile && f.name.endsWith(".blob")) {
                val sha = f.name.removeSuffix(".blob").lowercase()
                if (sha !in referencedShas) {
                    f.delete()
                }
            }
        }
    }

    private fun writeBytesWithSync(file: File, bytes: ByteArray) {
        FileOutputStream(file).use { fos ->
            fos.write(bytes)
            fos.flush()
            fos.fd.sync()
        }
    }

    private fun isSafeDirName(name: String): Boolean {
        return name.matches(Regex("^[a-zA-Z0-9._-]+$")) && !name.contains("..")
    }

    private fun toRepositorySuccess(pkg: PackageValidationResult.Success): RepositoryResult.Success {
        return RepositoryResult.Success(
            manifest = pkg.manifest,
            bands = pkg.bands,
            yearDataList = pkg.yearDataList,
            themes = pkg.themes,
            changeLog = pkg.changeLog,
            registry = pkg.registry,
            warnings = pkg.warnings,
        )
    }
}

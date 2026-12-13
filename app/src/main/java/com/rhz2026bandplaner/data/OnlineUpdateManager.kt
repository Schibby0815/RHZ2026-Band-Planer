package com.rhz2026bandplaner.data

import android.content.Context
import com.rhz2026bandplaner.logic.AlarmImpactSummary
import com.rhz2026bandplaner.logic.AlarmReconciliationResult
import com.rhz2026bandplaner.logic.FESTIVAL_ZONE
import com.rhz2026bandplaner.logic.SharedPrefsAlarmSyncStorage
import com.rhz2026bandplaner.logic.reconcileAlarmsFromActivePackage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong

data class OnlineUpdateStatusInfo(
    val lastSuccessfulCheckUtc: String?,
    val lastPublishedChangeUtc: String?,
    val lastLocalAdoptionUtc: String?,
    val activePackageSequence: Int,
    val activeYearDataVersion: Int,
    val isUsingLocalOnlinePackage: Boolean,
    val isOffline: Boolean = false,
    val lastStatusMessage: String? = null,
    val lastCheckUtc: String? = null,
    val highestAcceptedPackageSequence: Int = activePackageSequence,
    val isFallbackActive: Boolean = false,
    val fallbackMessage: String? = null,
    val alarmSyncPending: Boolean = false,
    val alarmSyncError: String? = null,
    val activeAlarmCount: Int = 0,
)

data class OnlineUpdateSummary(
    val targetPackageSequence: Int,
    val publishedAtUtc: String,
    val latestYear: Int,
    val targetYearDataVersion: Int,
    val newBandsCount: Int,
    val cancelledBandsCount: Int,
    val replacementBandsCount: Int,
    val scheduleChangesCount: Int,
    val signingChangesCount: Int,
    val festivalMetaChangesCount: Int,
    val affectedFavoriteBandNames: List<String>,
    val newChangeEntries: List<ChangeLogEntry>,
    val bandNamesById: Map<String, String>,
    val isActivationAllowedByBuild: Boolean,
    val isTestFeedData: Boolean,
    val affectedFavoriteAlarmNotes: List<String> = emptyList(),
)

data class PendingVerifiedOnlineUpdate(
    val verifiedPackage: VerifiedOnlinePackageResult.Valid,
    val summary: OnlineUpdateSummary,
    val confirmedPackageIndexSha256: String = FestivalDataPackageValidator.computeSha256(verifiedPackage.indexBytes),
    val confirmedFileHashes: Map<String, String> = verifiedPackage.index.files.associate { it.path to it.sha256.lowercase() },
)

sealed class OnlineUpdateCheckOutcome {
    data class UpToDate(val status: OnlineUpdateStatusInfo) : OnlineUpdateCheckOutcome()
    data class UpdateAvailable(
        val pending: PendingVerifiedOnlineUpdate,
        val status: OnlineUpdateStatusInfo,
    ) : OnlineUpdateCheckOutcome()
    data class UpdateDeferred(
        val pending: PendingVerifiedOnlineUpdate,
        val status: OnlineUpdateStatusInfo,
    ) : OnlineUpdateCheckOutcome()
    data class Offline(val status: OnlineUpdateStatusInfo) : OnlineUpdateCheckOutcome()
    data class Error(
        val message: String,
        val details: List<String>,
        val status: OnlineUpdateStatusInfo,
    ) : OnlineUpdateCheckOutcome()
}

sealed class OnlineUpdateApplyOutcome {
    data class Applied(
        val newSequence: Int,
        val activatedIndexSha256: String,
        val status: OnlineUpdateStatusInfo,
        val alarmReconciled: Boolean = true,
        val alarmSyncMessage: String? = null,
        val alarmImpactSummary: AlarmImpactSummary? = null,
        val securityFloorWarning: String? = null,
    ) : OnlineUpdateApplyOutcome()

    data class BlockedByPhaseLock(
        val message: String,
    ) : OnlineUpdateApplyOutcome()

    data class Failed(
        val message: String,
        val errors: List<String>,
    ) : OnlineUpdateApplyOutcome()
}

/**
 * Verhindert, dass parallele oder verspätet eintreffende Prüfresultate neuere Zustände überschreiben.
 * Jede neue Prüfung, jede Aktivierung und jeder Reset erhöht die monotone Generation.
 */
class OnlineUpdateSessionTracker {
    private val generation = AtomicLong(0L)

    fun beginCheck(): Long = generation.incrementAndGet()

    fun invalidateInFlightChecks(): Long = generation.incrementAndGet()

    fun isCurrent(requestId: Long): Boolean = generation.get() == requestId

    fun currentGeneration(): Long = generation.get()
}

/**
 * Zentrale Koordination für Hintergrund- & manuelle Online-Update-Prüfungen sowie
 * nutzerbestätigte, sichere lokale Datenübernahme (Phase 08 / 08A).
 *
 * Grundprinzipien:
 * - Prüft beim App-Start nicht-blockierend im Hintergrund (`Dispatchers.IO`).
 * - `lastSuccessfulCheckUtc` wird erst aktualisiert, wenn die jeweils erforderliche Signatur-,
 *   Integritäts- und Paketprüfung vollständig erfolgreich war.
 * - Dauerhafte Sicherheitsgrenze (`PackageSecurityFloor`) verhindert Rollbacks auch nach lokalem Rückfall
 *   und lehnt abweichende Paket-Inhalte bei identischer `packageSequence` strikt ab.
 * - Keine automatische Aktivierung ohne ausdrückliche Nutzerzustimmung; bei Aktivierung wird exakt das
 *   bestätigte Paket über seinen kryptografischen Index-Hash verifiziert und exklusiv zu Favoriten-Commits aktiviert.
 * - Produktive Online-Aktivierung bleibt bis zur sicheren Alarm-Nachführung in Phase 09 gesperrt;
 *   in `RHZ Archiv-Test` ist der vollständige simulierte End-to-End-Ablauf aktiv.
 */
object OnlineUpdateManager {

    private const val ONLINE_PREFS_NAME = "rockharz_online_update_prefs"
    private const val FESTIVAL_PREFS_NAME = "rockharz_prefs"

    const val KEY_LAST_CHECK_UTC = "last_online_check_utc"
    const val KEY_LAST_SUCCESSFUL_CHECK_UTC = "last_successful_online_check_utc"
    const val KEY_LAST_PUBLISHED_CHANGE_UTC = "last_published_change_utc"
    const val KEY_LAST_LOCAL_ADOPTION_UTC = "last_local_adoption_utc"
    const val KEY_DEFERRED_PACKAGE_SEQUENCE = "deferred_package_sequence"

    private val activationMutex = Mutex()

    fun readStatusInfo(
        context: Context,
        selectedYear: Int,
        currentManifest: FestivalManifest?,
        store: LocalPackageStore = LocalPackageStore(context),
        isOffline: Boolean = false,
        lastStatusMessage: String? = null,
        loadedLocalPackage: LoadedLocalOnlinePackage? = null,
    ): OnlineUpdateStatusInfo {
        val prefs = context.getSharedPreferences(ONLINE_PREFS_NAME, Context.MODE_PRIVATE)
        val localState = store.readActiveState()
        val floor = store.readSecurityFloor()

        val activeSequence = loadedLocalPackage?.index?.packageSequence
            ?: localState?.activeSequence
            ?: 1
        val isUsingLocalOnline = loadedLocalPackage != null || localState != null
        val yearVersion = currentManifest?.years?.firstOrNull { it.year == selectedYear }?.dataVersion ?: 1

        val highestAccepted = maxOf(floor.highestAcceptedSequence, activeSequence)
        val fallbackToBundled = !isUsingLocalOnline && highestAccepted > 1
        val isFallback = (loadedLocalPackage?.usedFallbackPackage == true) ||
            (localState?.isFallbackActive == true) ||
            fallbackToBundled
        val fallbackMsg = when {
            loadedLocalPackage?.fallbackReason != null -> loadedLocalPackage.fallbackReason
            localState?.isFallbackActive == true && !localState.fallbackReason.isNullOrBlank() -> localState.fallbackReason
            fallbackToBundled -> "Lokaler Rückfall aktiv: Verwende App-Basisstand (Paket #1), da zuvor übernommenes Paket #$highestAccepted beschädigt oder nicht verfügbar war."
            isFallback -> "Lokaler Rückfall aktiv: Verwende älteres validiertes Paket #$activeSequence (höchste Sicherheitsgrenze: Paket #$highestAccepted)."
            else -> null
        }

        val alarmSyncState = try {
            SharedPrefsAlarmSyncStorage(context).load()
        } catch (_: Exception) {
            null
        }
        val alarmSyncPending = (loadedLocalPackage?.alarmSyncPending == true) ||
            (localState?.alarmSyncPending == true) ||
            (alarmSyncState?.hasPendingSync == true)
        val alarmSyncError = localState?.alarmSyncLastError ?: alarmSyncState?.lastSyncError

        return OnlineUpdateStatusInfo(
            lastSuccessfulCheckUtc = prefs.getString(KEY_LAST_SUCCESSFUL_CHECK_UTC, null),
            lastPublishedChangeUtc = prefs.getString(KEY_LAST_PUBLISHED_CHANGE_UTC, null),
            lastLocalAdoptionUtc = loadedLocalPackage?.activatedAtUtc
                ?: localState?.activatedAtUtc
                ?: prefs.getString(KEY_LAST_LOCAL_ADOPTION_UTC, null),
            activePackageSequence = activeSequence,
            activeYearDataVersion = yearVersion,
            isUsingLocalOnlinePackage = isUsingLocalOnline,
            isOffline = isOffline,
            lastStatusMessage = lastStatusMessage,
            lastCheckUtc = prefs.getString(KEY_LAST_CHECK_UTC, null),
            highestAcceptedPackageSequence = highestAccepted,
            isFallbackActive = isFallback,
            fallbackMessage = fallbackMsg,
            alarmSyncPending = alarmSyncPending,
            alarmSyncError = alarmSyncError,
            activeAlarmCount = alarmSyncState?.trackedAlarms?.size ?: 0,
        )
    }

    fun deferUpdate(context: Context, packageSequence: Int) {
        val prefs = context.getSharedPreferences(ONLINE_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_DEFERRED_PACKAGE_SEQUENCE, packageSequence).commit()
    }

    fun getDeferredSequence(context: Context): Int {
        val prefs = context.getSharedPreferences(ONLINE_PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_DEFERRED_PACKAGE_SEQUENCE, -1)
    }

    fun clearOnlineUpdateStateForTesting(context: Context) {
        val prefs = context.getSharedPreferences(ONLINE_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
    }

    /**
     * Führt eine vollständige Online-Update-Prüfung (Index -> Ed25519-Signatur -> Dateien -> Prüfsummen/Schemata/Regeln)
     * vollständig auf [Dispatchers.IO] aus, ohne Daten zu aktivieren.
     *
     * `KEY_LAST_SUCCESSFUL_CHECK_UTC` wird erst nach vollständig bestandener Signatur-, Integritäts-
     * und Paketprüfung aktualisiert (niemals bei manipulierten, unvollständigen oder abgelehnten Paketen).
     */
    suspend fun checkForUpdates(
        context: Context,
        selectedYear: Int,
        isManualCheck: Boolean,
        transport: OnlineFeedTransport = OnlineUpdateEnvironment.createTransport(context),
        store: LocalPackageStore = LocalPackageStore(context),
        trustedKeys: List<TrustedSigningKey> = OnlineUpdateEnvironment.trustedKeys,
        expectedChannel: String = OnlineUpdateEnvironment.expectedChannel,
        isActivationAllowed: Boolean = OnlineUpdateEnvironment.isOnlineActivationAllowed,
        nowUtc: String = Instant.now().toString(),
    ): OnlineUpdateCheckOutcome = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(ONLINE_PREFS_NAME, Context.MODE_PRIVATE)
        // Letzte Prüfung (unabhängig vom Erfolg) separat protokollieren
        prefs.edit().putString(KEY_LAST_CHECK_UTC, nowUtc).commit()

        val localActive = store.loadActiveOrFallbackPackage()
        val currentBaseline = localActive?.repositoryResult ?: loadBundledBaseline(context)
        val activeSequence = localActive?.index?.packageSequence ?: 1
        val currentManifest = currentBaseline?.manifest
        val effectiveFloor = buildEffectiveSecurityFloor(store.readSecurityFloor(), currentManifest)

        // 1. Offline-Erkennung
        if (!transport.isNetworkAvailable(context)) {
            val status = readStatusInfo(
                context = context,
                selectedYear = selectedYear,
                currentManifest = currentManifest,
                store = store,
                isOffline = true,
                lastStatusMessage = "Keine Internetverbindung – lokale Festivaldaten werden offline genutzt.",
                loadedLocalPackage = localActive,
            )
            return@withContext OnlineUpdateCheckOutcome.Offline(status)
        }

        // 2. Falls noch keine vertrauenswürdigen Produktions-Public-Keys hinterlegt sind
        if (trustedKeys.isEmpty()) {
            val status = readStatusInfo(
                context = context,
                selectedYear = selectedYear,
                currentManifest = currentManifest,
                store = store,
                isOffline = false,
                lastStatusMessage = "Online-Datenpaket-Endpunkt ist für den Produktivbetrieb noch nicht freigeschaltet.",
                loadedLocalPackage = localActive,
            )
            return@withContext OnlineUpdateCheckOutcome.UpToDate(status)
        }

        // 3. Signierten Paketindex & Signatur abrufen
        val indexFetch = transport.fetchRelativeFile("package_index.json", SafeOnlineHttpClient.MAX_INDEX_BYTES)
        val indexBytes = when (indexFetch) {
            is TransportFetchResult.Offline -> {
                val status = readStatusInfo(
                    context, selectedYear, currentManifest, store, isOffline = true,
                    lastStatusMessage = indexFetch.reason,
                    loadedLocalPackage = localActive,
                )
                return@withContext OnlineUpdateCheckOutcome.Offline(status)
            }
            is TransportFetchResult.Failure -> {
                val status = readStatusInfo(
                    context, selectedYear, currentManifest, store, isOffline = false,
                    lastStatusMessage = indexFetch.reason,
                    loadedLocalPackage = localActive,
                )
                return@withContext OnlineUpdateCheckOutcome.Error(indexFetch.reason, listOf(indexFetch.reason), status)
            }
            is TransportFetchResult.Success -> indexFetch.bytes
        }

        val sigFetch = transport.fetchRelativeFile("package_index.json.sig", SafeOnlineHttpClient.MAX_SIGNATURE_BYTES)
        val sigText = when (sigFetch) {
            is TransportFetchResult.Offline -> {
                val status = readStatusInfo(
                    context, selectedYear, currentManifest, store, isOffline = true,
                    lastStatusMessage = sigFetch.reason,
                    loadedLocalPackage = localActive,
                )
                return@withContext OnlineUpdateCheckOutcome.Offline(status)
            }
            is TransportFetchResult.Failure -> {
                val status = readStatusInfo(
                    context, selectedYear, currentManifest, store, isOffline = false,
                    lastStatusMessage = sigFetch.reason,
                    loadedLocalPackage = localActive,
                )
                return@withContext OnlineUpdateCheckOutcome.Error(sigFetch.reason, listOf(sigFetch.reason), status)
            }
            is TransportFetchResult.Success -> {
                val (decoded, err) = OnlinePackageVerifier.decodeStrictUtf8(sigFetch.bytes, "package_index.json.sig")
                if (err != null || decoded == null) {
                    val status = readStatusInfo(
                        context, selectedYear, currentManifest, store,
                        lastStatusMessage = err,
                        loadedLocalPackage = localActive,
                    )
                    return@withContext OnlineUpdateCheckOutcome.Error(
                        err ?: "Ungültige Signaturdatei.",
                        listOf(err ?: "Ungültige Signaturdatei."),
                        status,
                    )
                }
                decoded
            }
        }

        // 4. Signatur-, Schlüssel-, Kanal- & Rollback-Sicherheitsgrenzen-Prüfung VOR Download der Nutzdateien
        val minAllowedSequence = maxOf(activeSequence, effectiveFloor.highestAcceptedSequence)
        val indexVerify = OnlinePackageVerifier.verifySignedIndex(
            indexBytes = indexBytes,
            signatureText = sigText,
            trustedKeys = trustedKeys,
            expectedChannel = expectedChannel,
            minPackageSequence = minAllowedSequence,
            securityFloor = effectiveFloor,
        )
        val validIndex = when (indexVerify) {
            is SignedIndexVerificationResult.Invalid -> {
                val msg = indexVerify.errors.firstOrNull() ?: "Signaturprüfung fehlgeschlagen."
                val status = readStatusInfo(
                    context, selectedYear, currentManifest, store,
                    lastStatusMessage = msg,
                    loadedLocalPackage = localActive,
                )
                return@withContext OnlineUpdateCheckOutcome.Error(msg, indexVerify.errors, status)
            }
            is SignedIndexVerificationResult.Valid -> indexVerify.index
        }

        // 5. Bereits aktuell (identische Sequenz)? -> Inhaltliche Gleichheit zwingend prüfen!
        if (validIndex.packageSequence == activeSequence) {
            val sameSeqErrors = verifySameSequenceAgainstActive(
                context = context,
                validIndex = validIndex,
                indexBytes = indexBytes,
                localActive = localActive,
                currentBaseline = currentBaseline,
            )
            if (sameSeqErrors.isNotEmpty()) {
                val msg = sameSeqErrors.first()
                val status = readStatusInfo(
                    context, selectedYear, currentManifest, store,
                    lastStatusMessage = msg,
                    loadedLocalPackage = localActive,
                )
                return@withContext OnlineUpdateCheckOutcome.Error(msg, sameSeqErrors, status)
            }

            // Erst nach vollständig bestandener Signatur- & Inhaltsgleichheitsprüfung als erfolgreiche Prüfung verbuchen!
            val editor = prefs.edit().putString(KEY_LAST_SUCCESSFUL_CHECK_UTC, nowUtc)
            if (prefs.getString(KEY_LAST_PUBLISHED_CHANGE_UTC, null).isNullOrBlank()) {
                editor.putString(KEY_LAST_PUBLISHED_CHANGE_UTC, validIndex.publishedAt)
            }
            editor.commit()

            val status = readStatusInfo(
                context = context,
                selectedYear = selectedYear,
                currentManifest = currentManifest,
                store = store,
                isOffline = false,
                lastStatusMessage = "Deine Festivaldaten sind bereits auf dem neuesten Stand.",
                loadedLocalPackage = localActive,
            )
            return@withContext OnlineUpdateCheckOutcome.UpToDate(status)
        }

        // 6. Alle im signierten Index gebundenen Nutzdateien laden – unveränderte Medien (`band_images/`)
        //    werden über ihren exakten SHA-256-Hash lokal wiederverwendet (Vermeidung unnötiger Mehrfachdownloads).
        val fileBytesMap = LinkedHashMap<String, ByteArray>()
        var totalPackageBytes = 0L
        val offlineImageStore = ImageCacheManager.getOfflineStore(context)
        for (binding in validIndex.files) {
            if (binding.sizeBytes > FestivalDataPackageValidator.MAX_FILE_SIZE_BYTES) {
                val msg = "Datei '${binding.path}' überschreitet das Größenlimit."
                val status = readStatusInfo(
                    context, selectedYear, currentManifest, store,
                    lastStatusMessage = msg,
                    loadedLocalPackage = localActive,
                )
                return@withContext OnlineUpdateCheckOutcome.Error(msg, listOf(msg), status)
            }
            if (MediaValidator.isAllowedBinaryMediaPath(binding.path)) {
                val reusedBytes = tryReuseVerifiedLocalMedia(
                    context = context,
                    store = store,
                    offlineStore = offlineImageStore,
                    binding = binding,
                )
                if (reusedBytes != null) {
                    totalPackageBytes += reusedBytes.size.toLong()
                    if (totalPackageBytes > FestivalDataPackageValidator.MAX_TOTAL_PACKAGE_SIZE_BYTES) {
                        val maxMb = FestivalDataPackageValidator.MAX_TOTAL_PACKAGE_SIZE_BYTES / (1024L * 1024L)
                        val msg = "Gesamtgröße des Datenpakets überschreitet $maxMb MB."
                        val status = readStatusInfo(
                            context, selectedYear, currentManifest, store,
                            lastStatusMessage = msg,
                            loadedLocalPackage = localActive,
                        )
                        return@withContext OnlineUpdateCheckOutcome.Error(msg, listOf(msg), status)
                    }
                    fileBytesMap[binding.path] = reusedBytes
                    continue
                }
            }
            val fetchRes = transport.fetchRelativeFile(binding.path, binding.sizeBytes)
            when (fetchRes) {
                is TransportFetchResult.Offline -> {
                    val status = readStatusInfo(
                        context, selectedYear, currentManifest, store,
                        isOffline = true,
                        lastStatusMessage = fetchRes.reason,
                        loadedLocalPackage = localActive,
                    )
                    return@withContext OnlineUpdateCheckOutcome.Offline(status)
                }
                is TransportFetchResult.Failure -> {
                    val status = readStatusInfo(
                        context, selectedYear, currentManifest, store,
                        lastStatusMessage = fetchRes.reason,
                        loadedLocalPackage = localActive,
                    )
                    return@withContext OnlineUpdateCheckOutcome.Error(fetchRes.reason, listOf(fetchRes.reason), status)
                }
                is TransportFetchResult.Success -> {
                    totalPackageBytes += fetchRes.bytes.size.toLong()
                    if (totalPackageBytes > FestivalDataPackageValidator.MAX_TOTAL_PACKAGE_SIZE_BYTES) {
                        val maxMb = FestivalDataPackageValidator.MAX_TOTAL_PACKAGE_SIZE_BYTES / (1024L * 1024L)
                        val msg = "Gesamtgröße des Downloads überschreitet $maxMb MB."
                        val status = readStatusInfo(
                            context, selectedYear, currentManifest, store,
                            lastStatusMessage = msg,
                            loadedLocalPackage = localActive,
                        )
                        return@withContext OnlineUpdateCheckOutcome.Error(msg, listOf(msg), status)
                    }
                    fileBytesMap[binding.path] = fetchRes.bytes
                }
            }
        }

        // 7. Vollständige Verifikation (Prüfsummen, UTF-8, doppelte Schlüssel, Schemata, Fachregeln, Identitäts-, Sicherheitsboden- & Archivschutz)
        val fullVerify = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = indexBytes,
            signatureText = sigText,
            fileBytesMap = fileBytesMap,
            trustedKeys = trustedKeys,
            expectedChannel = expectedChannel,
            minPackageSequence = minAllowedSequence,
            currentBaseline = currentBaseline,
            currentYearFileHashes = currentBaseline?.manifest?.years
                ?.mapNotNull { yr -> yr.checksumSha256?.let { yr.year to it } }
                ?.toMap()
                ?: emptyMap(),
            securityFloor = effectiveFloor,
        )

        val verified = when (fullVerify) {
            is VerifiedOnlinePackageResult.Invalid -> {
                val msg = fullVerify.errors.firstOrNull() ?: "Heruntergeladenes Datenpaket ist ungültig."
                val status = readStatusInfo(
                    context, selectedYear, currentManifest, store,
                    lastStatusMessage = msg,
                    loadedLocalPackage = localActive,
                )
                return@withContext OnlineUpdateCheckOutcome.Error(msg, fullVerify.errors, status)
            }
            is VerifiedOnlinePackageResult.Valid -> fullVerify
        }

        // 8. ERST JETZT (nach 100 % bestandener Signatur-, Integritäts- & Paketprüfung) als erfolgreiche Prüfung verbuchen!
        prefs.edit()
            .putString(KEY_LAST_SUCCESSFUL_CHECK_UTC, nowUtc)
            .putString(KEY_LAST_PUBLISHED_CHANGE_UTC, verified.index.publishedAt)
            .commit()

        // 9. Änderungszusammenfassung & Prüfung auf betroffene eigene Favoriten berechnen
        val summary = buildUpdateSummary(
            context = context,
            currentBaseline = currentBaseline,
            verified = verified,
            selectedYear = selectedYear,
            isActivationAllowed = isActivationAllowed,
            isTestFeed = expectedChannel == "archive_test",
        )
        val pending = PendingVerifiedOnlineUpdate(
            verifiedPackage = verified,
            summary = summary,
            confirmedPackageIndexSha256 = FestivalDataPackageValidator.computeSha256(verified.indexBytes),
            confirmedFileHashes = verified.index.files.associate { it.path to it.sha256.lowercase() },
        )

        val status = readStatusInfo(
            context = context,
            selectedYear = selectedYear,
            currentManifest = currentManifest,
            store = store,
            isOffline = false,
            lastStatusMessage = "Neues geprüftes Festival-Update verfügbar (Paket #${verified.index.packageSequence}).",
            loadedLocalPackage = localActive,
        )

        val deferredSeq = prefs.getInt(KEY_DEFERRED_PACKAGE_SEQUENCE, -1)
        if (!isManualCheck && deferredSeq == verified.index.packageSequence) {
            return@withContext OnlineUpdateCheckOutcome.UpdateDeferred(pending = pending, status = status)
        }

        OnlineUpdateCheckOutcome.UpdateAvailable(pending = pending, status = status)
    }

    /**
     * Übernimmt exakt das vom Nutzer bestätigte und vollständig geprüfte Update atomar
     * in den lokalen Speicher und führt anschließend innerhalb derselben seriellen Sperre
     * den dynamischen Alarmabgleich gegen das aktivierte Paket aus.
     */
    suspend fun applyPendingUpdate(
        context: Context,
        pending: PendingVerifiedOnlineUpdate,
        selectedYear: Int,
        store: LocalPackageStore = LocalPackageStore(context),
        isActivationAllowed: Boolean = OnlineUpdateEnvironment.isOnlineActivationAllowed,
        trustedKeys: List<TrustedSigningKey> = OnlineUpdateEnvironment.trustedKeys,
        expectedChannel: String = OnlineUpdateEnvironment.expectedChannel,
        expectedConfirmedIndexSha256: String = pending.confirmedPackageIndexSha256,
        favoriteSaveCoordinator: FavoriteSaveCoordinator? = null,
        nowUtc: String = Instant.now().toString(),
        clock: Clock = Clock.system(FESTIVAL_ZONE),
        onBeforePointerCommit: (() -> Unit)? = null,
        onBeforeSecurityFloorWrite: (() -> Unit)? = null,
        alarmReconcilerOverride: (() -> AlarmReconciliationResult)? = null,
    ): OnlineUpdateApplyOutcome = withContext(Dispatchers.IO) {
        activationMutex.withLock {
            if (!isActivationAllowed) {
                return@withLock OnlineUpdateApplyOutcome.BlockedByPhaseLock(
                    "Die produktive Übernahme von Online-Datenpaketen ist bis zum Abschluss der Sicherheits-, Kompatibilitäts- und Beta-Freigabeprüfungen gesperrt."
                )
            }

            val executeActivation: suspend () -> OnlineUpdateApplyOutcome = {
                // 1. Prüfe kryptografisch, dass exakt das bestätigte Paket aktiviert wird
                val actualIndexSha = FestivalDataPackageValidator.computeSha256(pending.verifiedPackage.indexBytes)
                val actualBindings = pending.verifiedPackage.index.files.associate { it.path to it.sha256.lowercase() }
                if (!actualIndexSha.equals(expectedConfirmedIndexSha256, ignoreCase = true) ||
                    actualBindings != pending.confirmedFileHashes
                ) {
                    OnlineUpdateApplyOutcome.Failed(
                        message = "Das zu aktivierende Paket stimmt nicht mehr mit dem vom Nutzer bestätigten Paket überein.",
                        errors = listOf("Bestätigter Paket-Hash stimmt nicht überein."),
                    )
                } else {
                    val localActive = store.loadActiveOrFallbackPackage()
                    val currentBaseline = localActive?.repositoryResult ?: loadBundledBaseline(context)
                    val currentHashes = currentBaseline?.manifest?.years
                        ?.mapNotNull { yr -> yr.checksumSha256?.let { yr.year to it } }
                        ?.toMap()
                        ?: emptyMap()
                    val effectiveFloor = buildEffectiveSecurityFloor(store.readSecurityFloor(), currentBaseline?.manifest)

                    // 2. Vollständige erneute Verifikation gegen aktuellen Zustand & Sicherheitsboden vor Staging
                    val reVerify = OnlinePackageVerifier.verifyCompletePackage(
                        indexBytes = pending.verifiedPackage.indexBytes,
                        signatureText = pending.verifiedPackage.signatureText,
                        fileBytesMap = pending.verifiedPackage.fileBytesMap,
                        trustedKeys = trustedKeys,
                        expectedChannel = expectedChannel,
                        minPackageSequence = maxOf(
                            localActive?.index?.packageSequence ?: 1,
                            effectiveFloor.highestAcceptedSequence,
                        ),
                        currentBaseline = currentBaseline,
                        currentYearFileHashes = currentHashes,
                        securityFloor = effectiveFloor,
                    )

                    when (reVerify) {
                        is VerifiedOnlinePackageResult.Invalid -> {
                            OnlineUpdateApplyOutcome.Failed(
                                message = reVerify.errors.firstOrNull() ?: "Erneute Sicherheitsprüfung vor Aktivierung fehlgeschlagen.",
                                errors = reVerify.errors,
                            )
                        }
                        is VerifiedOnlinePackageResult.Valid -> {
                            val activation = store.stageAndActivate(
                                verified = reVerify,
                                activatedAtUtc = nowUtc,
                                currentBaseline = currentBaseline,
                                currentYearFileHashes = currentHashes,
                                expectedConfirmedIndexSha256 = expectedConfirmedIndexSha256,
                                onBeforePointerCommit = onBeforePointerCommit,
                                onBeforeSecurityFloorWrite = onBeforeSecurityFloorWrite,
                            )

                            when (activation) {
                                is LocalActivationResult.Failed -> {
                                    OnlineUpdateApplyOutcome.Failed(
                                        message = activation.errors.firstOrNull() ?: "Aktivierung fehlgeschlagen.",
                                        errors = activation.errors,
                                    )
                                }
                                is LocalActivationResult.Activated -> {
                                    val prefs = context.getSharedPreferences(ONLINE_PREFS_NAME, Context.MODE_PRIVATE)
                                    prefs.edit()
                                        .putString(KEY_LAST_LOCAL_ADOPTION_UTC, activation.state.activatedAtUtc)
                                        .putString(KEY_LAST_PUBLISHED_CHANGE_UTC, reVerify.index.publishedAt)
                                        .remove(KEY_DEFERRED_PACKAGE_SEQUENCE)
                                        .commit()

                                    // 3. Dynamischer Alarmabgleich AUSSCHLIESSLICH nach erfolgreicher Paketaktivierung
                                    val fallbackTargetKey = activation.state.alarmSyncTargetKey
                                        ?: "seq=${activation.index.packageSequence}|sha=${activation.indexSha256}"
                                    val alarmResult = try {
                                        if (alarmReconcilerOverride != null) {
                                            val customRes = alarmReconcilerOverride.invoke()
                                            store.markAlarmSyncResult(
                                                targetKey = activation.state.alarmSyncTargetKey ?: customRes.targetKey ?: fallbackTargetKey,
                                                success = customRes.success,
                                                completedAtUtc = nowUtc,
                                                errorMessage = customRes.errorMessage,
                                            )
                                            customRes
                                        } else {
                                            reconcileAlarmsFromActivePackage(
                                                context = context,
                                                clock = clock,
                                                localStore = store,
                                                forceReschedule = false,
                                            )
                                        }
                                    } catch (_: Throwable) {
                                        val errText = "Erinnerungen konnten noch nicht vollständig aktualisiert werden."
                                        store.markAlarmSyncResult(
                                            targetKey = fallbackTargetKey,
                                            success = false,
                                            completedAtUtc = nowUtc,
                                            errorMessage = errText,
                                        )
                                        AlarmReconciliationResult(
                                            success = false,
                                            activeYear = null,
                                            scheduledCount = 0,
                                            updatedCount = 0,
                                            cancelledCount = 0,
                                            unchangedCount = 0,
                                            failedEventIds = listOf("reconcile_exception"),
                                            errorMessage = errText,
                                            targetKey = fallbackTargetKey,
                                            impactSummary = AlarmImpactSummary(failedEventIds = listOf("reconcile_exception")),
                                        )
                                    }

                                    val impactNotice = alarmResult.impactSummary.buildUserNotice()
                                    val alarmNotice = when {
                                        !alarmResult.success -> alarmResult.errorMessage
                                            ?: "Erinnerungen konnten noch nicht vollständig aktualisiert werden."
                                        impactNotice != null -> impactNotice
                                        else -> null
                                    }
                                    val baseStatusMsg = "Festivaldaten erfolgreich aktualisiert (Paket #${activation.index.packageSequence})."
                                    val combinedStatusMsg = if (alarmNotice != null) {
                                        "$baseStatusMsg $alarmNotice"
                                    } else {
                                        baseStatusMsg
                                    }

                                    val status = readStatusInfo(
                                        context = context,
                                        selectedYear = selectedYear,
                                        currentManifest = reVerify.validatedPackage.manifest,
                                        store = store,
                                        isOffline = false,
                                        lastStatusMessage = combinedStatusMsg,
                                    )
                                    OnlineUpdateApplyOutcome.Applied(
                                        newSequence = activation.index.packageSequence,
                                        activatedIndexSha256 = activation.indexSha256,
                                        status = status,
                                        alarmReconciled = alarmResult.success,
                                        alarmSyncMessage = alarmNotice,
                                        alarmImpactSummary = alarmResult.impactSummary,
                                        securityFloorWarning = activation.securityFloorWarning,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val effectiveCoordinator = favoriteSaveCoordinator ?: FavoriteSaveRuntime.getOrCreate(
                context,
                context.getSharedPreferences(FESTIVAL_PREFS_NAME, Context.MODE_PRIVATE),
            )
            effectiveCoordinator.runExclusiveWithFavorites {
                executeActivation()
            }
        }
    }

    private fun buildEffectiveSecurityFloor(
        storedFloor: PackageSecurityFloor,
        currentManifest: FestivalManifest?,
    ): PackageSecurityFloor {
        if (currentManifest == null) return storedFloor
        val mergedYears = storedFloor.highestAcceptedYearVersions.toMutableMap()
        for (yr in currentManifest.years) {
            mergedYears[yr.year] = maxOf(mergedYears[yr.year] ?: 0, yr.dataVersion)
        }
        val mergedLatest = maxOf(storedFloor.highestAcceptedLatestYear ?: 0, currentManifest.latestYear)
        return storedFloor.copy(
            highestAcceptedYearVersions = mergedYears,
            highestAcceptedLatestYear = mergedLatest,
        )
    }

    private fun verifySameSequenceAgainstActive(
        context: Context,
        validIndex: SignedPackageIndex,
        indexBytes: ByteArray,
        localActive: LoadedLocalOnlinePackage?,
        currentBaseline: RepositoryResult.Success?,
    ): List<String> {
        if (localActive != null) {
            return OnlinePackageVerifier.verifySameSequenceMatchesActiveContent(
                candidateIndex = validIndex,
                candidateIndexBytes = indexBytes,
                activeIndexBytes = localActive.indexBytes,
                activeFileHashes = localActive.index.files.associate { it.path to it.sha256.lowercase() },
                activeFileSizes = localActive.index.files.associate { it.path to it.sizeBytes },
                activeYearVersions = localActive.index.years.associate { it.year to it.dataVersion },
                activeLatestYear = localActive.index.latestYear,
            )
        }

        // Aktiver Stand sind die gebündelten App-Assets (Sequenz 1)
        val manifest = currentBaseline?.manifest
            ?: return listOf("Aktiver Basisstand konnte für den Inhaltsvergleich nicht geladen werden.")

        val assetHashes = mutableMapOf<String, String>()
        val assetSizes = mutableMapOf<String, Long>()
        val expectedAssetPaths = buildList {
            add("manifest.json")
            add("bands.json")
            add("id_registry.json")
            add("themes.json")
            add("changelog.json")
            manifest.years.forEach { add(it.dataUrl) }
            BundledPackageChecksums.EXPECTED_CHECKSUMS.keys
                .filter { MediaValidator.isAllowedBinaryMediaPath(it) }
                .sorted()
                .forEach { add(it) }
        }
        for (relPath in expectedAssetPaths) {
            val raw = try {
                context.assets.open(relPath).use { it.readBytes() }
            } catch (e: Exception) {
                return listOf("Basis-Asset '$relPath' konnte nicht gelesen werden: ${e.message}")
            }
            assetHashes[relPath] = FestivalDataPackageValidator.computeSha256(raw).lowercase()
            assetSizes[relPath] = raw.size.toLong()
        }

        return OnlinePackageVerifier.verifySameSequenceMatchesActiveContent(
            candidateIndex = validIndex,
            candidateIndexBytes = indexBytes,
            activeIndexBytes = null,
            activeFileHashes = assetHashes,
            activeFileSizes = assetSizes,
            activeYearVersions = manifest.years.associate { it.year to it.dataVersion },
            activeLatestYear = manifest.latestYear,
        )
    }

    private fun loadBundledBaseline(context: Context): RepositoryResult.Success? {
        return when (val bundled = AssetFestivalRepository(context).loadBundledPackage()) {
            is RepositoryResult.Success -> bundled
            is RepositoryResult.Error -> null
        }
    }

    private fun buildUpdateSummary(
        context: Context,
        currentBaseline: RepositoryResult.Success?,
        verified: VerifiedOnlinePackageResult.Valid,
        selectedYear: Int,
        isActivationAllowed: Boolean,
        isTestFeed: Boolean,
    ): OnlineUpdateSummary {
        val existingChangeIds = currentBaseline?.changeLog?.map { it.changeId }?.toSet() ?: emptySet()
        val dedupedNewChanges = LinkedHashMap<String, ChangeLogEntry>()
        for (entry in verified.validatedPackage.changeLog) {
            if (entry.changeId !in existingChangeIds) {
                dedupedNewChanges.putIfAbsent(entry.changeId, entry)
            }
        }
        val newChanges = dedupedNewChanges.values.toList()

        val allEventsById = verified.validatedPackage.yearDataList
            .flatMap { it.second }
            .associateBy { it.eventId }
        val bandNamesById = verified.validatedPackage.bands.associate { it.bandId to it.name }

        var newBands = 0
        var cancelledBands = 0
        var replacementBands = 0
        var scheduleChanges = 0
        var signingChanges = 0
        var metaChanges = 0

        for (ch in newChanges) {
            val evtType = ch.eventId?.let { allEventsById[it]?.type }
            when (ch.type) {
                ChangeType.NEW_BAND -> newBands++
                ChangeType.BAND_CANCELLED -> cancelledBands++
                ChangeType.REPLACEMENT_BAND -> replacementBands++
                ChangeType.NEW_SIGNING, ChangeType.CANCELLED_SIGNING -> signingChanges++
                ChangeType.DAY_SHIFT, ChangeType.TIME_SHIFT, ChangeType.STAGE_SHIFT -> {
                    if (evtType == EventType.SIGNING) signingChanges++ else scheduleChanges++
                }
                ChangeType.FESTIVAL_DATE_CHANGE, ChangeType.PROGRAM_STATUS_CHANGE -> metaChanges++
            }
        }

        // Prüfe, ob eigene gespeicherte Favoriten (über alle vorhandenen Festivaljahre) betroffen sind!
        val festPrefs = context.getSharedPreferences(FESTIVAL_PREFS_NAME, Context.MODE_PRIVATE)
        val allUserFavoriteEventIds = mutableSetOf<String>()
        val allUserFavoriteBandIds = mutableSetOf<String>()

        val baselineEventsById = currentBaseline?.yearDataList
            ?.flatMap { it.second }
            ?.associateBy { it.eventId }
            ?: emptyMap()

        for (yr in verified.validatedPackage.manifest.years) {
            val favsForYr = FestivalRepositoryManager.getPersistedFavoritesForYear(festPrefs, yr.year)
            allUserFavoriteEventIds.addAll(favsForYr)
            for (favId in favsForYr) {
                val bId = allEventsById[favId]?.bandId ?: baselineEventsById[favId]?.bandId
                if (!bId.isNullOrBlank()) {
                    allUserFavoriteBandIds.add(bId)
                }
            }
        }

        val affectedFavoriteNames = linkedSetOf<String>()
        val alarmNotes = linkedSetOf<String>()
        val reminderMinutes = festPrefs.getInt("reminder_minutes", 5)
        val activeAlarmYear = FestivalRepositoryManager.resolveActiveAlarmYear(
            verified.validatedPackage.yearDataList.map { it.first }
        )
        val activeFestivalId = activeAlarmYear?.let { "rhz-$it" }

        for (ch in newChanges) {
            val directHit = ch.eventId != null && ch.eventId in allUserFavoriteEventIds
            val bandHit = ch.bandId != null && ch.bandId in allUserFavoriteBandIds
            if (directHit || bandHit) {
                val bName = ch.bandId?.let { bandNamesById[it] }
                    ?: ch.eventId?.let { allEventsById[it]?.bandId }?.let { bandNamesById[it] }
                if (!bName.isNullOrBlank()) {
                    affectedFavoriteNames.add(bName)
                }
                if (reminderMinutes != -1 && (activeFestivalId == null || ch.festivalId == activeFestivalId)) {
                    when (ch.type) {
                        ChangeType.TIME_SHIFT, ChangeType.DAY_SHIFT ->
                            alarmNotes.add("Erinnerungen für geänderte Auftrittszeiten werden nach Übernahme automatisch angepasst.")
                        ChangeType.STAGE_SHIFT ->
                            alarmNotes.add("Bühnenänderungen werden im Erinnerungstext automatisch aktualisiert.")
                        ChangeType.BAND_CANCELLED, ChangeType.CANCELLED_SIGNING ->
                            alarmNotes.add("Erinnerungen abgesagter Favoriten werden deaktiviert; die Favoritenmarkierung bleibt erhalten.")
                        else -> Unit
                    }
                }
            }
        }

        val targetYearVer = verified.validatedPackage.manifest.years
            .firstOrNull { it.year == selectedYear }?.dataVersion
            ?: verified.validatedPackage.manifest.years.firstOrNull { it.year == verified.index.latestYear }?.dataVersion
            ?: 1

        return OnlineUpdateSummary(
            targetPackageSequence = verified.index.packageSequence,
            publishedAtUtc = verified.index.publishedAt,
            latestYear = verified.index.latestYear,
            targetYearDataVersion = targetYearVer,
            newBandsCount = newBands,
            cancelledBandsCount = cancelledBands,
            replacementBandsCount = replacementBands,
            scheduleChangesCount = scheduleChanges,
            signingChangesCount = signingChanges,
            festivalMetaChangesCount = metaChanges,
            affectedFavoriteBandNames = affectedFavoriteNames.toList(),
            newChangeEntries = newChanges,
            bandNamesById = bandNamesById,
            isActivationAllowedByBuild = isActivationAllowed,
            isTestFeedData = isTestFeed,
            affectedFavoriteAlarmNotes = alarmNotes.toList(),
        )
    }

    /**
     * Prüft vor einem Netzwerkdownload, ob eine im signierten Paketindex gebundene Bilddatei
     * bereits inhaltsidentisch (exakte Größe, gültige Magic Bytes, exakter SHA-256) in
     * `LocalPackageStore`, `BandImageOfflineStore` oder den gebündelten App-Assets vorliegt.
     */
    internal fun tryReuseVerifiedLocalMedia(
        context: Context,
        store: LocalPackageStore,
        offlineStore: BandImageOfflineStore,
        binding: SignedFileBinding,
    ): ByteArray? {
        return tryReuseVerifiedLocalMediaFromSources(
            binding = binding,
            store = store,
            offlineStore = offlineStore,
            bundledAssetReader = { assetPath ->
                try {
                    context.assets.open(assetPath).use { it.readBytes() }
                } catch (_: Exception) {
                    null
                }
            },
        )
    }

    /**
     * UI-/Context-unabhängige Variante zur deterministischen Prüfung der SHA-256-Wiederverwendung
     * (verhindert unnötige Mehrfachdownloads unveränderter Bandfotos bei Folgeupdates).
     */
    internal fun tryReuseVerifiedLocalMediaFromSources(
        binding: SignedFileBinding,
        store: LocalPackageStore? = null,
        offlineStore: BandImageOfflineStore? = null,
        bundledAssetReader: ((String) -> ByteArray?)? = null,
    ): ByteArray? {
        if (!MediaValidator.isAllowedBinaryMediaPath(binding.path)) return null
        if (binding.sizeBytes <= 0L || binding.sizeBytes > ImageCacheManager.MAX_SINGLE_FILE_BYTES) return null

        // 1. Lokaler Paketspeicher (deduplizierter media_blobs-Pool oder aktives/vorheriges Paket)
        store?.readVerifiedMediaBlobBySha256(binding.sha256, binding.sizeBytes, binding.path)?.let {
            return it
        }

        // 2. Persistenter Offline-Bildspeicher (filesDir/band_images_offline)
        offlineStore?.findVerifiedBytesBySha256(binding.sha256, binding.sizeBytes, binding.path)?.let {
            return it
        }

        // 3. Gebündelte App-Assets (nur bei exakter Größe, gültigen Magic Bytes und exaktem SHA-256)
        val bundledBytes = try {
            bundledAssetReader?.invoke(binding.path)
        } catch (_: Exception) {
            null
        }
        if (bundledBytes != null &&
            bundledBytes.size.toLong() == binding.sizeBytes &&
            MediaValidator.isValidImageMagicBytes(bundledBytes, binding.path) &&
            FestivalDataPackageValidator.computeSha256(bundledBytes).equals(binding.sha256, ignoreCase = true)
        ) {
            return bundledBytes
        }

        return null
    }
}

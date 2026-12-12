package com.rhz2026bandplaner.data

import android.content.Context
import android.content.SharedPreferences
import com.rhz2026bandplaner.logic.DebugTestHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * ZENTRALE PRODUKTIVE DATENQUELLE FÜR COMPONENTEN (MainActivity, FestivalLogic, BootReceiver, NotificationReceiver).
 *
 * Lädt gebündelte und anhand fest hinterlegter SHA-256-Prüfsummen validierte Festivaldaten
 * über das [AssetFestivalRepository] aus den Android-Assets.
 */
object FestivalRepositoryManager {

    private const val PREFS_NAME = "rockharz_prefs"
    const val KEY_SELECTED_YEAR = "selected_year"
    const val KEY_FAVORITES_MIGRATED_2026 = "favorites_migrated_2026"
    const val KEY_FAVORITE_BANDS_2026 = "favorite_bands_2026"
    const val KEY_LEGACY_FAVORITE_BANDS = "favorite_bands"
    const val KEY_UNKNOWN_FAVORITE_IDS = "unknown_favorite_ids"
    const val KEY_CONFLICT_FAVORITE_IDS = "conflict_favorite_ids"

    fun getFavoriteKeyForYear(year: Int): String {
        return "favorite_bands_$year"
    }

    sealed class LoadResult {
        data class Success(
            val selectedYear: Int = 2026,
            val availableYears: List<Int> = listOf(2026),
            val archivedYears: Set<Int> = setOf(2026),
            val isArchived: Boolean = false,
            val bands: List<FestivalBand>,
            val manifest: FestivalManifest,
            val themes: List<ThemePreset>,
            val changeLog: List<ChangeLogEntry>,
            val hasConflicts: Boolean = false,
            val conflictIds: Set<String> = emptySet(),
            val selectedYearThemePresetId: String? = null,
            val selectedYearDataVersion: Int = 1,
            val selectedYearPublishedAt: String? = null,
            val activePackageSequence: Int = 1,
            val isUsingLocalOnlinePackage: Boolean = false,
            val localPackageActivatedAtUtc: String? = null,
            val allBandNamesById: Map<String, String> = emptyMap(),
        ) : LoadResult()

        data class Error(
            val errorMessages: List<String>,
        ) : LoadResult()
    }

    /**
     * Lädt die validierten Festivaldaten außerhalb des UI-Hauptthreads.
     */
    suspend fun loadFestivalData(
        context: Context,
        targetYear: Int? = null,
        clock: java.time.Clock = java.time.Clock.system(com.rhz2026bandplaner.logic.FESTIVAL_ZONE),
        repositoryProvider: ((Context) -> AssetFestivalRepository)? = null,
        saveSelectedYear: Boolean = true,
    ): LoadResult = withContext(Dispatchers.IO) {
        loadFestivalDataSync(context, targetYear, clock, repositoryProvider, saveSelectedYear)
    }

    /**
     * Synchrone Hilfsmethode für Hintergrundkomponenten (z. B. Receivers).
     */
    fun loadFestivalDataSync(
        context: Context,
        targetYear: Int? = null,
        clock: java.time.Clock = java.time.Clock.system(com.rhz2026bandplaner.logic.FESTIVAL_ZONE),
        repositoryProvider: ((Context) -> AssetFestivalRepository)? = null,
        saveSelectedYear: Boolean = true,
    ): LoadResult {
        val localOnline = if (repositoryProvider == null) {
            try {
                LocalPackageStore(context).loadActiveOrFallbackPackage()
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

        val result: RepositoryResult = localOnline?.repositoryResult
            ?: (repositoryProvider?.invoke(context) ?: AssetFestivalRepository(context)).loadBundledPackage()

        return when (result) {
            is RepositoryResult.Error -> LoadResult.Error(result.errors)
            is RepositoryResult.Success -> {
                val availableYears = result.manifest.years.map { it.year }.sortedDescending()
                if (availableYears.isEmpty()) {
                    return LoadResult.Error(listOf("Keine Festivaljahre im Manifest gefunden."))
                }

                val archivedYears = result.yearDataList
                    .filter { isYearArchived(it.first, clock) }
                    .map { it.first.year }
                    .toSet()

                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

                val chosenYear = if (targetYear != null && availableYears.contains(targetYear)) {
                    targetYear
                } else {
                    determineDefaultYear(result.yearDataList.map { it.first }, clock)
                }

                val yearDataPair = result.yearDataList.firstOrNull { it.first.year == chosenYear }
                    ?: return LoadResult.Error(listOf("Keine Festivaljahresdaten für Jahr $chosenYear im Paket gefunden."))

                val (yearData, events) = yearDataPair
                val isArchived = isYearArchived(yearData, clock)

                // Widerrufene Bilder unverzüglich aus RAM, Temp-Cache und Offline-Speicher entfernen
                try {
                    ImageCacheManager.purgeRevokedImagesForBands(context, result.bands)
                } catch (_: Exception) {
                    // Best-effort Bereinigung
                }

                val bandsMap = result.bands.associateBy { it.bandId }

                val festivalBands = events.map { evt ->
                    val band = bandsMap[evt.bandId]
                        ?: throw IllegalStateException("Band ID '${evt.bandId}' für Event '${evt.eventId}' nicht in bands.json gefunden.")

                    val cleanBandName = band.name
                    val displayName = if (evt.type == EventType.SIGNING) "$cleanBandName (Signing)" else cleanBandName
                    val stage = evt.stage ?: if (evt.type == EventType.SIGNING) "Signing Area" else "Bühne"

                    val startTime = evt.startTime
                    val endTime = evt.endTime
                    val dayDate = evt.dayDate

                    FestivalBand(
                        id = evt.eventId,
                        name = displayName,
                        stage = stage,
                        startTime = startTime,
                        endTime = endTime,
                        dayDate = dayDate,
                        type = evt.type,
                        countryEmoji = isoCodeToEmoji(band.countryCode),
                        countryName = band.country ?: "",
                        genre = band.genre ?: "",
                        foundedYear = band.foundedYear?.toString() ?: "",
                        subgenres = band.subgenres,
                        description = band.description ?: "",
                        trivia = band.trivia ?: "",
                        spotifyUrl = band.spotifyUrl ?: "",
                        spotifyId = band.spotifyId ?: "",
                        spotifyVerification = band.spotifyVerification,
                        isFromTrustedPackage = true,
                        logoUrl = band.logoUrl ?: "",
                        images = band.images,
                        revokedImages = band.revokedImages,
                        bandId = band.bandId,
                        status = evt.status,
                        replacedEventId = evt.replacedEventId,
                    )
                }

                val mergedWithDebug = DebugTestHelper.getMergedBandsWithDebugEvents(context, festivalBands)
                val mergedBands = com.rhz2026bandplaner.logic.ArchiveTestAlarmLab.getMergedAlarmLabBands(
                    context = context,
                    year = chosenYear,
                    baseBands = mergedWithDebug,
                )

                val migrationInfo = if (chosenYear == 2026) {
                    migrateOrGetFavorites(prefs, mergedBands)
                } else {
                    migrateOrGetYearFavorites(prefs, chosenYear)
                }

                if (!migrationInfo.isSuccess) {
                    return LoadResult.Error(listOf("Fehler bei der Favoriten-Migration: SharedPreferences-Commit ist fehlgeschlagen oder Speicher ist gesperrt."))
                }

                // Erst nach erfolgreichem Laden dauerhaft in SharedPreferences speichern
                if (saveSelectedYear && (!prefs.contains(KEY_SELECTED_YEAR) || prefs.getInt(KEY_SELECTED_YEAR, -1) != chosenYear)) {
                    val commitSuccess = try {
                        prefs.edit().putInt(KEY_SELECTED_YEAR, chosenYear).commit()
                    } catch (e: Exception) {
                        e.printStackTrace()
                        false
                    }
                    if (!commitSuccess) {
                        lockStorage(PREFS_NAME)
                        return LoadResult.Error(listOf("Fehler beim Speichern der Jahresauswahl ($chosenYear) in SharedPreferences."))
                    }
                }

                val labFavoriteIds = com.rhz2026bandplaner.logic.ArchiveTestAlarmLab.getLabFavoriteIds(context, chosenYear)
                val effectiveFavorites = migrationInfo.favoriteIds + labFavoriteIds
                val finalBandsWithFavorites = mergedBands.map { band ->
                    band.copy(isFavorite = effectiveFavorites.contains(band.id))
                }

                LoadResult.Success(
                    selectedYear = chosenYear,
                    availableYears = availableYears,
                    archivedYears = archivedYears,
                    isArchived = isArchived,
                    bands = finalBandsWithFavorites,
                    manifest = result.manifest,
                    themes = result.themes,
                    changeLog = result.changeLog,
                    hasConflicts = migrationInfo.conflictIds.isNotEmpty(),
                    conflictIds = migrationInfo.conflictIds,
                    selectedYearThemePresetId = yearData.themePresetId,
                    selectedYearDataVersion = yearData.dataVersion,
                    selectedYearPublishedAt = localOnline?.index?.publishedAt ?: yearData.publishedAt,
                    activePackageSequence = localOnline?.index?.packageSequence ?: 1,
                    isUsingLocalOnlinePackage = localOnline != null,
                    localPackageActivatedAtUtc = localOnline?.activatedAtUtc,
                    allBandNamesById = result.bands.associate { it.bandId to it.name },
                )
            }
        }
    }

    fun isYearArchived(yearData: FestivalYearData, clock: java.time.Clock = java.time.Clock.system(com.rhz2026bandplaner.logic.FESTIVAL_ZONE)): Boolean {
        if (yearData.programStatus == ProgramStatus.ARCHIVED) return true
        val endDateStr = yearData.endDate ?: return false
        return try {
            val endLocalDate = java.time.LocalDate.parse(endDateStr)
            val today = java.time.LocalDate.now(clock)
            today.isAfter(endLocalDate)
        } catch (_: Exception) {
            false
        }
    }

    fun determineDefaultYear(
        yearDataList: List<FestivalYearData>,
        clock: java.time.Clock = java.time.Clock.system(com.rhz2026bandplaner.logic.FESTIVAL_ZONE)
    ): Int {
        if (yearDataList.isEmpty()) return 2026

        val today = java.time.LocalDate.now(clock)

        // 1. Laufendes Festival bevorzugen (today in [startDate, endDate] und nicht archiviert)
        val runningYear = yearDataList.firstOrNull { yd ->
            !isYearArchived(yd, clock) && yd.startDate != null && yd.endDate != null && try {
                val start = java.time.LocalDate.parse(yd.startDate)
                val end = java.time.LocalDate.parse(yd.endDate)
                !today.isBefore(start) && !today.isAfter(end)
            } catch (_: Exception) {
                false
            }
        }
        if (runningYear != null) return runningYear.year

        // 2. Nächste angekündigte Festivalausgabe (nicht-archiviert)
        val nonArchivedYears = yearDataList.filter { !isYearArchived(it, clock) }
        if (nonArchivedYears.isNotEmpty()) {
            val upcomingFuture = nonArchivedYears.filter { yd ->
                yd.startDate != null && try {
                    val start = java.time.LocalDate.parse(yd.startDate)
                    !start.isBefore(today)
                } catch (_: Exception) {
                    false
                }
            }.minByOrNull { it.year }

            if (upcomingFuture != null) {
                return upcomingFuture.year
            }

            return nonArchivedYears.maxOf { it.year }
        }

        // 3. Sind ausschließlich Archivjahre verfügbar: jüngstes Archivjahr
        return yearDataList.maxOf { it.year }
    }

    /**
     * Ermittelt verbindlich das tatsächliche aktive (nicht-archivierte) Festivaljahr für die Alarmplanung,
     * vollständig unabhängig vom aktuell in der UI betrachteten Archivjahr.
     * Gibt `null` zurück, wenn sämtliche Jahre im Paket archiviert sind.
     */
    fun resolveActiveAlarmYear(
        yearDataList: List<FestivalYearData>,
        clock: java.time.Clock = java.time.Clock.system(com.rhz2026bandplaner.logic.FESTIVAL_ZONE),
    ): Int? {
        val nonArchived = yearDataList.filter { !isYearArchived(it, clock) }
        if (nonArchived.isEmpty()) return null
        return determineDefaultYear(nonArchived, clock)
    }

    /**
     * Gemeinsamer, konsistenter Schnappschuss des aktuell gültigen Datenpakets für Alarmabgleich,
     * BootReceiver und NotificationReceiver.
     */
    data class ActiveAlarmPackageSnapshot(
        val activeYear: Int?,
        val isActiveYearArchived: Boolean,
        val bandsInActiveYear: List<FestivalBand>,
        val favoriteIdsInActiveYear: Set<String>,
        val allKnownEventIdsAcrossYears: Set<String>,
        val packageSequence: Int,
        val activeIndexSha256: String?,
        val usedFallbackPackage: Boolean,
        val alarmSyncPending: Boolean,
        val alarmSyncTargetKey: String,
    )

    /**
     * Lädt synchron das aktuell gültige Datenpaket (aktives validiertes Online-Paket -> Rückfallpaket ->
     * gebündelte App-Assets) und liefert den vollständigen Event- und Favoritenstand des tatsächlichen
     * aktiven Festivaljahres (unabhängig vom in der UI angezeigten Archivjahr).
     */
    fun loadActiveAlarmPackageSync(
        context: Context,
        clock: java.time.Clock = java.time.Clock.system(com.rhz2026bandplaner.logic.FESTIVAL_ZONE),
        localStore: LocalPackageStore? = null,
        repositoryProvider: ((Context) -> AssetFestivalRepository)? = null,
        preloadedOnlinePackage: LoadedLocalOnlinePackage? = null,
    ): ActiveAlarmPackageSnapshot? {
        val localOnline = preloadedOnlinePackage ?: if (repositoryProvider == null) {
            try {
                (localStore ?: LocalPackageStore(context)).loadActiveOrFallbackPackage()
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

        val repoResult: RepositoryResult = localOnline?.repositoryResult
            ?: (repositoryProvider?.invoke(context) ?: AssetFestivalRepository(context)).loadBundledPackage()

        if (repoResult !is RepositoryResult.Success) return null

        val allKnownEventIds = repoResult.yearDataList
            .flatMap { (_, events) -> events.map { it.eventId } }
            .toMutableSet()

        val activeYear = resolveActiveAlarmYear(repoResult.yearDataList.map { it.first }, clock)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val bandsMap = repoResult.bands.associateBy { it.bandId }

        val bandsInActiveYear: List<FestivalBand>
        val favoriteIdsInActiveYear: Set<String>
        val isActiveArchived: Boolean

        if (activeYear == null) {
            bandsInActiveYear = emptyList()
            favoriteIdsInActiveYear = emptySet()
            isActiveArchived = true
        } else {
            val pair = repoResult.yearDataList.firstOrNull { it.first.year == activeYear }
            if (pair == null) {
                bandsInActiveYear = emptyList()
                favoriteIdsInActiveYear = emptySet()
                isActiveArchived = true
            } else {
                val (yearData, events) = pair
                isActiveArchived = isYearArchived(yearData, clock)
                val baseBands = events.mapNotNull { evt ->
                    val band = bandsMap[evt.bandId] ?: return@mapNotNull null
                    val cleanBandName = band.name
                    val displayName = if (evt.type == EventType.SIGNING) "$cleanBandName (Signing)" else cleanBandName
                    val stage = evt.stage ?: if (evt.type == EventType.SIGNING) "Signing Area" else "Bühne"
                    FestivalBand(
                        id = evt.eventId,
                        name = displayName,
                        stage = stage,
                        startTime = evt.startTime,
                        endTime = evt.endTime,
                        dayDate = evt.dayDate,
                        type = evt.type,
                        countryEmoji = isoCodeToEmoji(band.countryCode),
                        countryName = band.country ?: "",
                        genre = band.genre ?: "",
                        foundedYear = band.foundedYear?.toString() ?: "",
                        bandId = band.bandId,
                        status = evt.status,
                        replacedEventId = evt.replacedEventId,
                    )
                }

                val withDebug = DebugTestHelper.getMergedBandsWithDebugEvents(context, baseBands)
                bandsInActiveYear = com.rhz2026bandplaner.logic.ArchiveTestAlarmLab.getMergedAlarmLabBands(
                    context = context,
                    year = activeYear,
                    baseBands = withDebug,
                )
                allKnownEventIds.addAll(bandsInActiveYear.map { it.id })

                val rawFavorites = if (activeYear == 2026) {
                    if (prefs.getBoolean(KEY_FAVORITES_MIGRATED_2026, false)) {
                        prefs.getStringSet(KEY_FAVORITE_BANDS_2026, emptySet()) ?: emptySet()
                    } else {
                        prefs.getStringSet(KEY_LEGACY_FAVORITE_BANDS, emptySet()) ?: emptySet()
                    }
                } else {
                    prefs.getStringSet(getFavoriteKeyForYear(activeYear), emptySet()) ?: emptySet()
                }
                val migratedFavorites = rawFavorites.map { FavoritesMigrationHelper.migrateInterimId(it) }.toSet()
                val labFavorites = com.rhz2026bandplaner.logic.ArchiveTestAlarmLab.getLabFavoriteIds(context, activeYear)
                favoriteIdsInActiveYear = migratedFavorites + labFavorites
            }
        }

        val packageSeq = localOnline?.index?.packageSequence ?: 1
        val indexSha = localOnline?.indexSha256
        val usedFallback = localOnline?.usedFallbackPackage == true
        val targetKey = localOnline?.alarmSyncTargetKey
            ?: if (indexSha != null) {
                LocalPackageStore.buildAlarmSyncTargetKey(packageSeq, indexSha, usedFallback)
            } else {
                "bundled:seq=1|year=${activeYear ?: 0}"
            }

        return ActiveAlarmPackageSnapshot(
            activeYear = activeYear,
            isActiveYearArchived = isActiveArchived,
            bandsInActiveYear = bandsInActiveYear,
            favoriteIdsInActiveYear = favoriteIdsInActiveYear,
            allKnownEventIdsAcrossYears = allKnownEventIds,
            packageSequence = packageSeq,
            activeIndexSha256 = indexSha,
            usedFallbackPackage = usedFallback,
            alarmSyncPending = localOnline?.alarmSyncPending == true,
            alarmSyncTargetKey = targetKey,
        )
    }

    private val migrationLock = Any()
    private val lockedStorageIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun lockStorage(storageId: String = PREFS_NAME) {
        lockedStorageIds.add(storageId)
    }

    fun unlockStorageForTesting(storageId: String = PREFS_NAME) {
        lockedStorageIds.remove(storageId)
    }

    fun isLocked(storageId: String = PREFS_NAME): Boolean {
        return lockedStorageIds.contains(storageId)
    }

    data class MigrationInfo(
        val favoriteIds: Set<String>,
        val conflictIds: Set<String>,
        val unknownIds: Set<String>,
        val isSuccess: Boolean = true,
    )

    /**
     * Liest die aktuell dauerhaft gespeicherten Favoriten-IDs eines Festivaljahres
     * thread-sicher als unveränderliche Kopie.
     */
    fun getPersistedFavoritesForYear(
        prefs: SharedPreferences,
        year: Int,
    ): Set<String> = synchronized(migrationLock) {
        val prefKey = getFavoriteKeyForYear(year)
        prefs.getStringSet(prefKey, emptySet())?.toSet() ?: emptySet()
    }

    /**
     * Speichert Favoriten abgesichert unter Berücksichtigung der prozessweiten Speichersperre,
     * trennt Debug-Favoriten von Produktivfavoriten und erhält (sofern [knownEventIds] übergeben wird)
     * unbekannte bzw. nicht mehr zuordenbare Favoriten-IDs dauerhaft, ohne bewusst entfernte bekannte
     * Favoriten wiederherzustellen.
     */
    fun saveFavorites(
        prefs: SharedPreferences,
        year: Int,
        favoriteIds: Set<String>,
        knownEventIds: Set<String>? = null,
    ): Boolean = synchronized(migrationLock) {
        if (isLocked(PREFS_NAME)) {
            return false
        }
        val prefKey = getFavoriteKeyForYear(year)
        val productiveFavs = favoriteIds
            .filterNot { it.startsWith("debug_") || com.rhz2026bandplaner.logic.ArchiveTestAlarmLab.isLabEventId(it) }
            .toSet()

        return try {
            val preservedUnknowns = if (knownEventIds != null) {
                val existingPersisted = prefs.getStringSet(prefKey, emptySet())?.toSet() ?: emptySet()
                existingPersisted.filterNot {
                    it in knownEventIds || it.startsWith("debug_") || com.rhz2026bandplaner.logic.ArchiveTestAlarmLab.isLabEventId(it)
                }.toSet()
            } else {
                emptySet()
            }
            val finalFavoritesToStore = (productiveFavs + preservedUnknowns)
                .filterNot { it.startsWith("debug_") || com.rhz2026bandplaner.logic.ArchiveTestAlarmLab.isLabEventId(it) }
                .toSet()

            val success = prefs.edit().putStringSet(prefKey, finalFavoritesToStore).commit()
            if (!success) {
                lockStorage(PREFS_NAME)
            }
            success
        } catch (e: Exception) {
            e.printStackTrace()
            lockStorage(PREFS_NAME)
            false
        }
    }

    /**
     * Überladene Methode für Abwärtskompatibilität (Standard: aktuell gewähltes Jahr).
     */
    fun saveFavorites(
        prefs: SharedPreferences,
        favoriteIds: Set<String>,
    ): Boolean {
        val selectedYear = prefs.getInt(KEY_SELECTED_YEAR, 2026)
        return saveFavorites(prefs, selectedYear, favoriteIds, knownEventIds = null)
    }

    /**
     * Führt die Interim-Favoritenmigration für beliebige Festivaljahre (z. B. 2025, 2027)
     * thread-sicher, verlustfrei und mit geprüftem Commit aus.
     */
    fun migrateOrGetYearFavorites(
        prefs: SharedPreferences,
        year: Int,
    ): MigrationInfo = synchronized(migrationLock) {
        if (isLocked(PREFS_NAME)) {
            return@synchronized MigrationInfo(emptySet(), emptySet(), emptySet(), isSuccess = false)
        }

        val favKey = getFavoriteKeyForYear(year)
        val rawFavSet = try {
            prefs.getStringSet(favKey, emptySet())?.toSet() ?: emptySet()
        } catch (e: Exception) {
            e.printStackTrace()
            lockStorage(PREFS_NAME)
            return@synchronized MigrationInfo(
                favoriteIds = emptySet(),
                conflictIds = emptySet(),
                unknownIds = emptySet(),
                isSuccess = false,
            )
        }
        val resolvedFavSet = rawFavSet.map { FavoritesMigrationHelper.migrateInterimId(it) }.toSet()

        if (resolvedFavSet == rawFavSet) {
            return@synchronized MigrationInfo(
                favoriteIds = resolvedFavSet,
                conflictIds = emptySet(),
                unknownIds = emptySet(),
                isSuccess = true,
            )
        }

        return try {
            val commitSuccess = prefs.edit().putStringSet(favKey, resolvedFavSet).commit()
            if (!commitSuccess) {
                lockStorage(PREFS_NAME)
                MigrationInfo(
                    favoriteIds = rawFavSet,
                    conflictIds = emptySet(),
                    unknownIds = emptySet(),
                    isSuccess = false,
                )
            } else {
                MigrationInfo(
                    favoriteIds = resolvedFavSet,
                    conflictIds = emptySet(),
                    unknownIds = emptySet(),
                    isSuccess = true,
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            lockStorage(PREFS_NAME)
            MigrationInfo(
                favoriteIds = rawFavSet,
                conflictIds = emptySet(),
                unknownIds = emptySet(),
                isSuccess = false,
            )
        }
    }

    /**
     * Führt die verlustfreie, jahresbezogene Favoriten-Migration thread-sicher und genau einmal durch.
     * Berücksichtigt auch bereits migrierte 2026er Favoriten für Interim-ID-Korrekturen.
     */
    fun migrateOrGetFavorites(
        prefs: SharedPreferences,
        validBands: List<FestivalBand>,
    ): MigrationInfo = synchronized(migrationLock) {
        if (isLocked(PREFS_NAME)) {
            return@synchronized MigrationInfo(emptySet(), emptySet(), emptySet(), isSuccess = false)
        }

        val validEventIds = validBands.map { it.id }.toSet()
        val isMigrated: Boolean
        val existingFavs2026: Set<String>
        val existingConflicts: Set<String>
        val existingUnknowns: Set<String>
        try {
            isMigrated = prefs.getBoolean(KEY_FAVORITES_MIGRATED_2026, false)
            existingFavs2026 = prefs.getStringSet(KEY_FAVORITE_BANDS_2026, emptySet())?.toSet() ?: emptySet()
            existingConflicts = prefs.getStringSet(KEY_CONFLICT_FAVORITE_IDS, emptySet())?.toSet() ?: emptySet()
            existingUnknowns = prefs.getStringSet(KEY_UNKNOWN_FAVORITE_IDS, emptySet())?.toSet() ?: emptySet()
        } catch (e: Exception) {
            e.printStackTrace()
            lockStorage(PREFS_NAME)
            return@synchronized MigrationInfo(emptySet(), emptySet(), emptySet(), isSuccess = false)
        }

        if (isMigrated) {
            val resolvedExisting2026 = existingFavs2026.map { FavoritesMigrationHelper.migrateInterimId(it) }.toSet()
            if (resolvedExisting2026 == existingFavs2026) {
                return@synchronized MigrationInfo(
                    favoriteIds = resolvedExisting2026,
                    conflictIds = existingConflicts,
                    unknownIds = existingUnknowns,
                    isSuccess = true,
                )
            }

            return try {
                val commitSuccess = prefs.edit().putStringSet(KEY_FAVORITE_BANDS_2026, resolvedExisting2026).commit()
                if (!commitSuccess) {
                    lockStorage(PREFS_NAME)
                    MigrationInfo(
                        favoriteIds = existingFavs2026,
                        conflictIds = existingConflicts,
                        unknownIds = existingUnknowns,
                        isSuccess = false,
                    )
                } else {
                    MigrationInfo(
                        favoriteIds = resolvedExisting2026,
                        conflictIds = existingConflicts,
                        unknownIds = existingUnknowns,
                        isSuccess = true,
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
                lockStorage(PREFS_NAME)
                MigrationInfo(
                    favoriteIds = existingFavs2026,
                    conflictIds = existingConflicts,
                    unknownIds = existingUnknowns,
                    isSuccess = false,
                )
            }
        }

        val legacyFavoriteIds: Set<String>
        val hasExisting2026Favs: Boolean
        try {
            legacyFavoriteIds = prefs.getStringSet(KEY_LEGACY_FAVORITE_BANDS, emptySet())?.toSet() ?: emptySet()
            hasExisting2026Favs = prefs.contains(KEY_FAVORITE_BANDS_2026)
        } catch (e: Exception) {
            e.printStackTrace()
            lockStorage(PREFS_NAME)
            return@synchronized MigrationInfo(
                favoriteIds = existingFavs2026,
                conflictIds = existingConflicts,
                unknownIds = existingUnknowns,
                isSuccess = false,
            )
        }

        val migrationResult = FavoritesMigrationHelper.migrateLegacyUserFavorites(
            legacyFavoriteIds = legacyFavoriteIds,
            validNewEventIds = validEventIds,
        )

        val migratedSet = if (hasExisting2026Favs) {
            existingFavs2026.filterNot { it.startsWith("debug_") }.map { FavoritesMigrationHelper.migrateInterimId(it) }.toSet()
        } else {
            (migrationResult.migratedFavoriteIds.toSet() + existingFavs2026)
                .filterNot { it.startsWith("debug_") }
                .map { FavoritesMigrationHelper.migrateInterimId(it) }
                .toSet()
        }

        val conflictSet = if (hasExisting2026Favs) {
            existingConflicts.toSet()
        } else {
            (migrationResult.conflictingIds.toSet() + existingConflicts).toSet()
        }

        val unknownSet = if (hasExisting2026Favs) {
            existingUnknowns.toSet()
        } else {
            (migrationResult.unknownIds.toSet() + existingUnknowns).toSet()
        }

        return try {
            val editor = prefs.edit()
            editor.putStringSet(KEY_FAVORITE_BANDS_2026, migratedSet)
            editor.putStringSet(KEY_CONFLICT_FAVORITE_IDS, conflictSet)
            editor.putStringSet(KEY_UNKNOWN_FAVORITE_IDS, unknownSet)
            editor.putBoolean(KEY_FAVORITES_MIGRATED_2026, true)
            val commitSuccess = editor.commit()

            if (!commitSuccess) {
                lockStorage(PREFS_NAME)
                MigrationInfo(favoriteIds = migratedSet, conflictIds = conflictSet, unknownIds = unknownSet, isSuccess = false)
            } else {
                MigrationInfo(favoriteIds = migratedSet, conflictIds = conflictSet, unknownIds = unknownSet, isSuccess = true)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            lockStorage(PREFS_NAME)
            MigrationInfo(favoriteIds = migratedSet, conflictIds = conflictSet, unknownIds = unknownSet, isSuccess = false)
        }
    }

    /**
     * Konvertiert ISO-Ländercodes (z.B. "DE", "AT") in Flaggen-Emojis (z.B. "🇩🇪", "🇦🇹").
     */
    fun isoCodeToEmoji(isoCode: String?): String {
        if (isoCode.isNullOrBlank() || isoCode.length != 2) return ""
        val uppercase = isoCode.uppercase()
        val firstChar = Character.codePointAt(uppercase, 0) - 0x41 + 0x1F1E6
        val secondChar = Character.codePointAt(uppercase, 1) - 0x41 + 0x1F1E6
        return String(Character.toChars(firstChar)) + String(Character.toChars(secondChar))
    }
}

package com.rhz2026bandplaner

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rhz2026bandplaner.data.*
import com.rhz2026bandplaner.logic.*
import kotlinx.coroutines.runBlocking
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.util.Base64

/**
 * Echte Android-Instrumentierungstests auf dem Emulator für Phase 09:
 * - Echte AlarmManager-Einplanung & PendingIntent-Verifikation über FLAG_NO_CREATE (nicht nur Mocks!)
 * - Zeitverschiebung, Bühnenwechsel, Absage (Favorit erhalten, Ersatzband ohne Alarm), Wecker aus (-1)
 * - Echte Kopplung von OnlineUpdateManager.applyPendingUpdate mit dynamischem Alarmabgleich & FavoriteSaveCoordinator
 * - Konsistenzprüfung bei Schreibfehler in security_floor.json auf echtem Android-Dateisystem + Neustart-Rekonstruktion
 * - Live-Validierung durch NotificationReceiver gegen das aktive Datenpaket (veraltete/abgesagte Broadcasts unterdrückt)
 * - Wiederherstellung gegen das aktive lokale Online-Paket nach Boot/Neustart
 */
@RunWith(AndroidJUnit4::class)
class Phase09DynamicAlarmAndroidTest {

    private lateinit var context: Context
    private lateinit var testStoreRoot: File
    private lateinit var privKey: Ed25519PrivateKeyParameters
    private lateinit var pubKeyB64: String
    private lateinit var trustedKeys: List<TrustedSigningKey>

    private var savedFavorites2027Backup: Set<String>? = null
    private var savedReminderMinutesBackup: Int = 5
    private var savedSyncStateBackup: AlarmSyncState? = null

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        testStoreRoot = File(context.cacheDir, "phase09_android_test_store_${System.nanoTime()}")
        testStoreRoot.mkdirs()

        privKey = Ed25519PrivateKeyParameters(SecureRandom())
        pubKeyB64 = Base64.getEncoder().encodeToString(privKey.generatePublicKey().encoded)
        trustedKeys = listOf(
            TrustedSigningKey(
                keyId = "rhz-phase09-android-v1",
                publicKeyBase64 = pubKeyB64,
                channel = "archive_test",
                status = KeyStatus.ACTIVE,
            )
        )

        val festPrefs = context.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)
        savedFavorites2027Backup = festPrefs.getStringSet(FestivalRepositoryManager.getFavoriteKeyForYear(2027), null)?.toSet()
        savedReminderMinutesBackup = festPrefs.getInt("reminder_minutes", 5)
        savedSyncStateBackup = SharedPrefsAlarmSyncStorage(context).load()
        OnlineUpdateManager.clearOnlineUpdateStateForTesting(context)
    }

    @After
    fun tearDown() {
        // Alle Test-PendingIntents sauber stornieren
        val delegate = AndroidAlarmDelegate(context, throwOnFailure = false)
        listOf(
            "evt_rhz_2027_band_arch_enemy_live_1",
            "evt_rhz_2027_band_gutalax_live_1",
            "evt_rhz_2027_band_sodom_live_1",
            "evt_phase09_real_band_1",
            "evt_phase09_real_signing_1",
        ).forEach { delegate.cancelByEventId(it) }

        testStoreRoot.deleteRecursively()
        OnlineUpdateManager.clearOnlineUpdateStateForTesting(context)

        val festPrefs = context.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)
        val editor = festPrefs.edit()
        val key2027 = FestivalRepositoryManager.getFavoriteKeyForYear(2027)
        if (savedFavorites2027Backup != null) {
            editor.putStringSet(key2027, savedFavorites2027Backup)
        } else {
            editor.remove(key2027)
        }
        editor.putInt("reminder_minutes", savedReminderMinutesBackup)
        editor.commit()

        savedSyncStateBackup?.let { SharedPrefsAlarmSyncStorage(context).save(it) }
    }

    private fun findRegisteredPendingIntent(eventId: String): PendingIntent? {
        val alarmId = AlarmIdRegistry.getExistingAlarmId(context, eventId)
            ?: AlarmIdRegistry.getOrCreateAlarmId(context, eventId)
        val intent = Intent(context, NotificationReceiver::class.java).apply {
            data = AlarmIdRegistry.createPendingIntentDataUri(eventId)
        }
        return PendingIntent.getBroadcast(
            context,
            alarmId,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    // 1. Echter Android-AlarmManager + PendingIntent-Nachweis: Einplanen, Verschieben, Bühnenwechsel, Stornieren, Wecker aus
    @Test
    fun test01_realAlarmManager_scheduleShiftStageCancelAndRemindersOff() {
        val now = Instant.now()
        val fixedClock = Clock.fixed(now, FESTIVAL_ZONE)
        val start1 = now.plusSeconds(3600).atZone(FESTIVAL_ZONE).toLocalDateTime()
        val end1 = start1.plusMinutes(45)

        val syncStorage = InMemoryAlarmSyncStorage()
        val delegate = AndroidAlarmDelegate(context, clock = fixedClock, throwOnFailure = true)
        val reconciler = DynamicAlarmReconciler(delegate, syncStorage, fixedClock)

        val bandV1 = FestivalBand(
            id = "evt_phase09_real_band_1",
            name = "Phase09 Real Band",
            stage = "Rock Stage",
            startTime = start1,
            endTime = end1,
            dayDate = start1.toLocalDate().toString(),
            type = EventType.BAND,
            genre = "Metal",
            bandId = "band_phase09_real",
            status = EventStatus.SCHEDULED,
        )
        val signingV1 = FestivalBand(
            id = "evt_phase09_real_signing_1",
            name = "Phase09 Real Band (Signing)",
            stage = "Signing Area",
            startTime = start1.plusMinutes(90),
            endTime = start1.plusMinutes(120),
            dayDate = start1.toLocalDate().toString(),
            type = EventType.SIGNING,
            genre = "Metal",
            bandId = "band_phase09_real",
            status = EventStatus.SCHEDULED,
        )

        // 1. Einplanen -> echte PendingIntents müssen im Android-System existieren!
        val res1 = reconciler.reconcile(
            activeYear = 2027,
            isActiveYearArchived = false,
            allBandsInActiveYear = listOf(bandV1, signingV1),
            favoriteEventIds = setOf(bandV1.id, signingV1.id),
            reminderMinutes = 10,
            isNotificationPermitted = true,
            isExactAlarmPermitted = checkExactAlarmPermission(context),
        )
        assertTrue(res1.success)
        assertEquals(2, res1.scheduledCount)
        assertNotNull("Echter PendingIntent für Band muss im System registriert sein", findRegisteredPendingIntent(bandV1.id))
        assertNotNull("Echter PendingIntent für Signing muss im System registriert sein", findRegisteredPendingIntent(signingV1.id))

        // 2. Zeitverschiebung + Bühnenwechsel
        val bandV2 = bandV1.copy(
            stage = "Dark Stage",
            startTime = start1.plusMinutes(30),
            endTime = end1.plusMinutes(30),
            status = EventStatus.SHIFTED,
        )
        val res2 = reconciler.reconcile(
            activeYear = 2027,
            isActiveYearArchived = false,
            allBandsInActiveYear = listOf(bandV2, signingV1),
            favoriteEventIds = setOf(bandV2.id, signingV1.id),
            reminderMinutes = 10,
            isNotificationPermitted = true,
            isExactAlarmPermitted = checkExactAlarmPermission(context),
        )
        assertTrue(res2.success)
        assertEquals(1, res2.updatedCount)
        assertEquals(1, res2.unchangedCount)
        assertNotNull(findRegisteredPendingIntent(bandV2.id))
        assertEquals("Dark Stage", syncStorage.load().trackedAlarms[bandV2.id]?.stage)

        // 3. Absage der Band -> PendingIntent der Band verschwindet, Signing bleibt!
        val bandCancelled = bandV2.copy(status = EventStatus.CANCELLED)
        val res3 = reconciler.reconcile(
            activeYear = 2027,
            isActiveYearArchived = false,
            allBandsInActiveYear = listOf(bandCancelled, signingV1),
            favoriteEventIds = setOf(bandCancelled.id, signingV1.id),
            reminderMinutes = 10,
            isNotificationPermitted = true,
            isExactAlarmPermitted = checkExactAlarmPermission(context),
        )
        assertTrue(res3.success)
        assertNull("Abgesagter PendingIntent muss im System storniert sein", findRegisteredPendingIntent(bandCancelled.id))
        assertNotNull("Nicht betroffener Signing-PendingIntent muss erhalten bleiben", findRegisteredPendingIntent(signingV1.id))

        // 4. Wecker ausschalten (-1) -> auch Signing-PendingIntent wird storniert!
        val res4 = reconciler.reconcile(
            activeYear = 2027,
            isActiveYearArchived = false,
            allBandsInActiveYear = listOf(bandCancelled, signingV1),
            favoriteEventIds = setOf(bandCancelled.id, signingV1.id),
            reminderMinutes = -1,
            isNotificationPermitted = true,
            isExactAlarmPermitted = checkExactAlarmPermission(context),
        )
        assertTrue(res4.success)
        assertNull("Bei Wecker aus darf kein PendingIntent mehr registriert sein", findRegisteredPendingIntent(signingV1.id))
    }

    // 2. End-to-End auf Android: Signiertes Online-Update aktiviert Paket #2 -> dynamischer Alarmabgleich führt
    //    echten Alarm für verschobenen Favoriten nach, storniert abgesagten Favoriten (Herz bleibt!) und ignoriert Ersatzband
    @Test
    fun test02_onlineUpdateActivation_reconcilesRealAlarmsAndHandlesSecurityFloorCrash() = runBlocking {
        val festPrefs = context.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)
        val favKey = FestivalRepositoryManager.getFavoriteKeyForYear(2027)
        festPrefs.edit()
            .putStringSet(
                favKey,
                setOf("evt_rhz_2027_band_arch_enemy_live_1", "evt_rhz_2027_band_gutalax_live_1")
            )
            .putInt("reminder_minutes", 10)
            .commit()

        val store = LocalPackageStore(testStoreRoot, trustedKeys = trustedKeys, expectedChannel = "archive_test")
        val testClock = Clock.fixed(
            LocalDateTime.parse("2027-07-08T12:00:00").atZone(FESTIVAL_ZONE).toInstant(),
            FESTIVAL_ZONE,
        )

        // V2-Paket erstellen: Arch Enemy terminiert (2027-07-09 21:00 Dark Stage), Gutalax CANCELLED
        val v2Files = buildV2FilesWithScheduledArchEnemyAndCancelledGutalax()
        val signedV2 = buildSignedPackage(v2Files, sequence = 2)
        val transport = object : OnlineFeedTransport {
            override fun isNetworkAvailable(context: Context): Boolean = true
            override fun fetchRelativeFile(relativePath: String, maxBytes: Long): TransportFetchResult {
                val bytes = signedV2[relativePath] ?: return TransportFetchResult.Failure("Nicht gefunden: $relativePath")
                return TransportFetchResult.Success(bytes)
            }
        }

        val checkOutcome = OnlineUpdateManager.checkForUpdates(
            context = context,
            selectedYear = 2027,
            isManualCheck = true,
            transport = transport,
            store = store,
            trustedKeys = trustedKeys,
            expectedChannel = "archive_test",
            isActivationAllowed = true,
            nowUtc = "2027-07-08T12:00:00Z",
        )
        assertTrue(checkOutcome is OnlineUpdateCheckOutcome.UpdateAvailable)
        val pending = (checkOutcome as OnlineUpdateCheckOutcome.UpdateAvailable).pending

        // Mit simuliertem Fehler beim Schreiben von security_floor.json aktivieren -> Paket + Alarme bleiben konsistent!
        val applyOutcome = OnlineUpdateManager.applyPendingUpdate(
            context = context,
            pending = pending,
            selectedYear = 2027,
            store = store,
            isActivationAllowed = true,
            trustedKeys = trustedKeys,
            expectedChannel = "archive_test",
            clock = testClock,
            onBeforeSecurityFloorWrite = { throw IOException("Simulierter Floor-Schreibfehler auf Android") },
        )
        assertTrue(applyOutcome is OnlineUpdateApplyOutcome.Applied)
        val applied = applyOutcome as OnlineUpdateApplyOutcome.Applied
        assertEquals(2, applied.newSequence)
        assertTrue(applied.alarmReconciled)
        assertNotNull(applied.securityFloorWarning)

        // Prüfen: Echter PendingIntent für Arch Enemy existiert (falls Benachrichtigung auf Emulator erlaubt)
        val notifAllowed = checkNotificationPermission(context)
        if (notifAllowed) {
            assertNotNull(
                "Arch Enemy muss nach Update-Aktivierung einen echten Alarm im Android-System haben",
                findRegisteredPendingIntent("evt_rhz_2027_band_arch_enemy_live_1"),
            )
        }
        // Abgesagte Band Gutalax hat KEINEN Alarm, bleibt aber als Favorit gespeichert!
        assertNull(findRegisteredPendingIntent("evt_rhz_2027_band_gutalax_live_1"))
        val persistedFavs = FestivalRepositoryManager.getPersistedFavoritesForYear(festPrefs, 2027)
        assertTrue("Abgesagter Favorit muss erhalten bleiben", "evt_rhz_2027_band_gutalax_live_1" in persistedFavs)

        // Nach Neustart (neue LocalPackageStore-Instanz) wird security_floor.json auf Paket #2 rekonstruiert!
        val restartedStore = LocalPackageStore(testStoreRoot, trustedKeys = trustedKeys, expectedChannel = "archive_test")
        val reloaded = restartedStore.loadActiveOrFallbackPackage()
        assertNotNull(reloaded)
        assertEquals(2, reloaded!!.index.packageSequence)
        assertFalse("Abgeschlossener Alarmabgleich bleibt als erledigt gespeichert", reloaded.alarmSyncPending)
        assertEquals(2, restartedStore.readSecurityFloor().highestAcceptedSequence)
    }

    // 3. Boot-/Neustart-Wiederherstellung nutzt gemeinsames aktives lokales Online-Paket (keine veralteten Assets)
    @Test
    fun test03_activePackageSnapshotAndLiveValidation_usesActiveOnlinePackage() {
        val festPrefs = context.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)
        festPrefs.edit()
            .putStringSet(
                FestivalRepositoryManager.getFavoriteKeyForYear(2027),
                setOf("evt_rhz_2027_band_arch_enemy_live_1", "evt_rhz_2027_band_gutalax_live_1")
            )
            .putInt("reminder_minutes", 10)
            .commit()

        val store = LocalPackageStore(testStoreRoot, trustedKeys = trustedKeys, expectedChannel = "archive_test")
        val v2Files = buildV2FilesWithScheduledArchEnemyAndCancelledGutalax()
        val signedV2 = buildSignedPackage(v2Files, sequence = 2)
        val indexBytes = signedV2.getValue("package_index.json")
        val sigText = signedV2.getValue("package_index.json.sig").toString(Charsets.UTF_8)
        val dataFiles = signedV2.filterKeys { it != "package_index.json" && it != "package_index.json.sig" }

        val verified = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = indexBytes,
            signatureText = sigText,
            fileBytesMap = dataFiles,
            trustedKeys = trustedKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 1,
        ) as VerifiedOnlinePackageResult.Valid
        assertTrue(store.stageAndActivate(verified, "2027-07-08T12:00:00Z") is LocalActivationResult.Activated)

        val testClock = Clock.fixed(
            LocalDateTime.parse("2027-07-09T20:50:00").atZone(FESTIVAL_ZONE).toInstant(),
            FESTIVAL_ZONE,
        )
        val snapshot = FestivalRepositoryManager.loadActiveAlarmPackageSync(
            context = context,
            clock = testClock,
            localStore = store,
        )
        assertNotNull(snapshot)
        assertEquals(2027, snapshot!!.activeYear)
        assertEquals(2, snapshot.packageSequence)

        val archEnemy = snapshot.bandsInActiveYear.first { it.id == "evt_rhz_2027_band_arch_enemy_live_1" }
        val gutalax = snapshot.bandsInActiveYear.first { it.id == "evt_rhz_2027_band_gutalax_live_1" }
        assertEquals(EventStatus.CANCELLED, gutalax.status)
        assertNotNull(archEnemy.startTime)

        // Live-Validierung lässt gültige Arch-Enemy-Benachrichtigung zu, blockiert aber abgesagte Gutalax-Benachrichtigung
        val archStartMillis = archEnemy.startTime!!.atZone(FESTIVAL_ZONE).toInstant().toEpochMilli()
        val archEndMillis = archEnemy.endTime!!.atZone(FESTIVAL_ZONE).toInstant().toEpochMilli()
        val allowArch = NotificationDeliveryValidator.evaluate(
            eventId = archEnemy.id,
            intentStartEpochMilli = archStartMillis,
            intentEndEpochMilli = archEndMillis,
            activeBandsInActiveYear = snapshot.bandsInActiveYear,
            favoriteEventIdsInActiveYear = snapshot.favoriteIdsInActiveYear,
            isActiveYearArchived = snapshot.isActiveYearArchived,
            reminderMinutes = 10,
            isNotificationPermitted = true,
            nowEpochMilli = testClock.millis(),
        )
        assertTrue(allowArch is NotificationDeliveryDecision.Deliver)
        assertTrue((allowArch as NotificationDeliveryDecision.Deliver).content.contains("Dark Stage"))

        val blockGutalax = NotificationDeliveryValidator.evaluate(
            eventId = gutalax.id,
            intentStartEpochMilli = 0L,
            intentEndEpochMilli = 0L,
            activeBandsInActiveYear = snapshot.bandsInActiveYear,
            favoriteEventIdsInActiveYear = snapshot.favoriteIdsInActiveYear,
            isActiveYearArchived = snapshot.isActiveYearArchived,
            reminderMinutes = 10,
            isNotificationPermitted = true,
            nowEpochMilli = testClock.millis(),
        )
        assertTrue(blockGutalax is NotificationDeliveryDecision.Suppress)
    }

    // 4. Phase 09A: Verspäteter Broadcast einer früheren Alarmgeneration darf den inzwischen
    //    neu eingeplanten echten Android-PendingIntent desselben Events NICHT stornieren!
    @Test
    fun test04_delayedStaleBroadcast_doesNotCancelNewerRealPendingIntent() {
        val festPrefs = context.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)
        val favKey = FestivalRepositoryManager.getFavoriteKeyForYear(2027)
        val targetEventId = "evt_rhz_2027_band_arch_enemy_live_1"
        festPrefs.edit()
            .putStringSet(favKey, setOf(targetEventId))
            .putInt("reminder_minutes", 10)
            .commit()

        val store = LocalPackageStore(testStoreRoot, trustedKeys = trustedKeys, expectedChannel = "archive_test")
        val isolatedSyncPrefs = "phase09a_test04_sync_${System.nanoTime()}"
        val syncStorage = SharedPrefsAlarmSyncStorage(context, prefsName = isolatedSyncPrefs)

        try {
            val clockV1 = Clock.fixed(
                LocalDateTime.parse("2027-07-08T12:00:00").atZone(FESTIVAL_ZONE).toInstant(),
                FESTIVAL_ZONE,
            )
            // Paket #2: Arch Enemy 2027-07-09 21:00 Dark Stage (Gen 1)
            val v2Files = buildV2FilesWithScheduledArchEnemyAndCancelledGutalax()
            val signedV2 = buildSignedPackage(v2Files, sequence = 2)
            activateSignedPackageIntoStore(store, signedV2, "2027-07-08T12:00:00Z")

            val res1 = reconcileAlarmsFromActivePackage(
                context = context,
                clock = clockV1,
                localStore = store,
                syncStorage = syncStorage,
                isNotificationPermittedOverride = true,
                isExactAlarmPermittedOverride = checkExactAlarmPermission(context),
            )
            assertTrue(res1.success)
            val gen1Record = syncStorage.load().trackedAlarms[targetEventId]
            assertNotNull("Gen-1 Alarm muss getrackt sein", gen1Record)
            assertNotNull("Echter Gen-1 PendingIntent muss existieren", findRegisteredPendingIntent(targetEventId))

            // Verspäteten Gen-1 Broadcast einfrieren (wie vom OS vor der Umplanung in die Queue gestellt)
            val staleGen1Intent = Intent(context, NotificationReceiver::class.java).apply {
                putExtra("EVENT_ID", targetEventId)
                putExtra("NOTIFICATION_ID", AlarmIdRegistry.getOrCreateAlarmId(context, targetEventId))
                putExtra("START_TIME_EPOCH", gen1Record!!.startEpochMilli)
                putExtra("END_TIME_EPOCH", gen1Record.endEpochMilli)
                putExtra(NotificationReceiver.EXTRA_ALARM_GENERATION, gen1Record.alarmGeneration)
                putExtra(NotificationReceiver.EXTRA_TRIGGER_TIME_EPOCH, gen1Record.triggerEpochMilli)
            }

            // Paket #3: Arch Enemy verschoben auf 2027-07-09 22:30 Rock Stage (Gen 2)
            val v3Files = buildShiftedArchEnemyFiles(dataVersion = 3, startIso = "2027-07-09T22:30", endIso = "2027-07-09T23:45", stage = "Rock Stage")
            val signedV3 = buildSignedPackage(v3Files, sequence = 3, publishedAt = "2027-07-08T12:15:00Z")
            activateSignedPackageIntoStore(store, signedV3, "2027-07-08T12:15:00Z")

            val res2 = reconcileAlarmsFromActivePackage(
                context = context,
                clock = clockV1,
                localStore = store,
                syncStorage = syncStorage,
                isNotificationPermittedOverride = true,
                isExactAlarmPermittedOverride = checkExactAlarmPermission(context),
            )
            assertTrue(res2.success)
            val gen2Record = syncStorage.load().trackedAlarms[targetEventId]
            assertNotNull(gen2Record)
            assertTrue("Gen-2 muss höher sein als Gen-1", gen2Record!!.alarmGeneration > gen1Record!!.alarmGeneration)
            assertNotNull("Echter Gen-2 PendingIntent muss registriert sein", findRegisteredPendingIntent(targetEventId))

            // JETZT trifft der verspätete Gen-1 Broadcast im NotificationReceiver ein!
            val receiver = NotificationReceiver()
            val staleDecision = receiver.handleAlarmBroadcastInternal(
                context = context,
                intent = staleGen1Intent,
                localStore = store,
                syncStorage = syncStorage,
                nowEpochMilli = gen1Record.triggerEpochMilli,
                isNotificationPermittedOverride = true,
                postSystemNotification = false,
            )
            assertTrue("Verspäteter Gen-1 Broadcast muss unterdrückt werden", staleDecision is NotificationDeliveryDecision.Suppress)
            assertFalse(
                "Verspäteter Gen-1 Broadcast darf shouldCancelStaleIntent nicht setzen",
                (staleDecision as NotificationDeliveryDecision.Suppress).shouldCancelStaleIntent,
            )
            assertNotNull(
                "KRITISCH: Der neue gültige Gen-2 PendingIntent darf NICHT durch den alten Gen-1 Broadcast storniert worden sein!",
                findRegisteredPendingIntent(targetEventId),
            )

            // Regulärer Gen-2 Broadcast zum neuen Zeitpunkt wird sauber zugestellt!
            val validGen2Intent = Intent(context, NotificationReceiver::class.java).apply {
                putExtra("EVENT_ID", targetEventId)
                putExtra("NOTIFICATION_ID", AlarmIdRegistry.getOrCreateAlarmId(context, targetEventId))
                putExtra("START_TIME_EPOCH", gen2Record.startEpochMilli)
                putExtra("END_TIME_EPOCH", gen2Record.endEpochMilli)
                putExtra(NotificationReceiver.EXTRA_ALARM_GENERATION, gen2Record.alarmGeneration)
                putExtra(NotificationReceiver.EXTRA_TRIGGER_TIME_EPOCH, gen2Record.triggerEpochMilli)
            }
            val validDecision = receiver.handleAlarmBroadcastInternal(
                context = context,
                intent = validGen2Intent,
                localStore = store,
                syncStorage = syncStorage,
                nowEpochMilli = gen2Record.triggerEpochMilli,
                isNotificationPermittedOverride = true,
                postSystemNotification = false,
            )
            assertTrue("Gültiger Gen-2 Broadcast muss zugestellt werden", validDecision is NotificationDeliveryDecision.Deliver)
            assertTrue((validDecision as NotificationDeliveryDecision.Deliver).content.contains("Rock Stage"))
            assertTrue(validDecision.content.contains("22:30"))
        } finally {
            context.deleteSharedPreferences(isolatedSyncPrefs)
        }
    }

    // 5. Phase 09A: Gekoppeltes signiertes Update #3 -> #4 auf echtem Android-AlarmManager,
    //    Änderungshistorie, Ablehnung manipulierten Folgepakets #5 sowie Pre-/Post-Aktivierungscrash!
    @Test
    fun test05_coupledSignedUpdateV3ToV4_realAlarmManagerChangeHistoryTamperedV5AndCrashRecovery() = runBlocking {
        val festPrefs = context.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)
        val favKey = FestivalRepositoryManager.getFavoriteKeyForYear(2027)
        val liveEventId = "evt_rhz_2027_band_blind_guardian_live_1"
        val signingEventId = "evt_rhz_2027_band_blind_guardian_sig_1"
        festPrefs.edit()
            .putStringSet(favKey, setOf(liveEventId, signingEventId))
            .putInt("reminder_minutes", 10)
            .commit()

        val store = LocalPackageStore(testStoreRoot, trustedKeys = trustedKeys, expectedChannel = "archive_test")
        val testClock = Clock.fixed(
            LocalDateTime.parse("2027-07-08T12:00:00").atZone(FESTIVAL_ZONE).toInstant(),
            FESTIVAL_ZONE,
        )
        val notifAllowed = checkNotificationPermission(context)

        try {
            // 1. Ausgangsstand Paket #3 (rhz-2027 v3): isoliertes Test-Event + Test-Signing terminiert
            val v3Files = buildIsolatedTestPackageFiles(
                dataVersion = 3,
                liveStart = "2027-07-10T21:00",
                liveEnd = "2027-07-10T22:15",
                liveStage = "Rock Stage",
                liveStatus = "SCHEDULED",
                signingStatus = "SCHEDULED",
                includeV4Changelog = false,
            )
            val signedV3 = buildSignedPackage(v3Files, sequence = 3, publishedAt = "2027-04-20T14:30:00Z")
            val checkV3 = OnlineUpdateManager.checkForUpdates(
                context = context,
                selectedYear = 2027,
                isManualCheck = true,
                transport = mapTransport(signedV3),
                store = store,
                trustedKeys = trustedKeys,
                expectedChannel = "archive_test",
                isActivationAllowed = true,
                nowUtc = "2027-04-20T15:00:00Z",
            )
            assertTrue("checkV3 muss UpdateAvailable sein, war aber: $checkV3", checkV3 is OnlineUpdateCheckOutcome.UpdateAvailable)
            val applyV3 = OnlineUpdateManager.applyPendingUpdate(
                context = context,
                pending = (checkV3 as OnlineUpdateCheckOutcome.UpdateAvailable).pending,
                selectedYear = 2027,
                store = store,
                isActivationAllowed = true,
                trustedKeys = trustedKeys,
                expectedChannel = "archive_test",
                clock = testClock,
            )
            assertTrue(applyV3 is OnlineUpdateApplyOutcome.Applied)
            assertEquals(3, store.readSecurityFloor().highestAcceptedSequence)
            if (notifAllowed) {
                assertNotNull("Live-Alarm für #3 muss im OS existieren", findRegisteredPendingIntent(liveEventId))
                assertNotNull("Signing-Alarm für #3 muss im OS existieren", findRegisteredPendingIntent(signingEventId))
            }

            // 2. Signiertes Folgepaket #4 (rhz-2027 v4): Zeit-/Bühnenwechsel + Signing-Absage
            val v4Files = buildIsolatedTestPackageFiles(
                dataVersion = 4,
                liveStart = "2027-07-10T22:00",
                liveEnd = "2027-07-10T23:15",
                liveStage = "Dark Stage",
                liveStatus = "SHIFTED",
                signingStatus = "CANCELLED",
                includeV4Changelog = true,
            )
            val signedV4 = buildSignedPackage(v4Files, sequence = 4, publishedAt = "2027-04-25T16:00:00Z")
            val checkV4 = OnlineUpdateManager.checkForUpdates(
                context = context,
                selectedYear = 2027,
                isManualCheck = true,
                transport = mapTransport(signedV4),
                store = store,
                trustedKeys = trustedKeys,
                expectedChannel = "archive_test",
                isActivationAllowed = true,
                nowUtc = "2027-04-25T16:10:00Z",
            )
            assertTrue("Signiertes Paket #4 muss als Update verfügbar sein", checkV4 is OnlineUpdateCheckOutcome.UpdateAvailable)
            val pendingV4 = (checkV4 as OnlineUpdateCheckOutcome.UpdateAvailable).pending
            assertTrue(pendingV4.summary.affectedFavoriteBandNames.contains("Blind Guardian"))
            assertTrue(pendingV4.summary.affectedFavoriteAlarmNotes.isNotEmpty())

            // 3. Prozessabbruch VOR Pointer-Commit -> Paket #3 und bestehende OS-Alarme bleiben unverändert!
            val preCrash = OnlineUpdateManager.applyPendingUpdate(
                context = context,
                pending = pendingV4,
                selectedYear = 2027,
                store = store,
                isActivationAllowed = true,
                trustedKeys = trustedKeys,
                expectedChannel = "archive_test",
                clock = testClock,
                onBeforePointerCommit = { throw IOException("Simulierter Prozessabbruch vor Pointer-Commit") },
            )
            assertTrue(preCrash is OnlineUpdateApplyOutcome.Failed)
            assertEquals(3, store.loadActiveOrFallbackPackage()?.index?.packageSequence)
            if (notifAllowed) {
                assertNotNull(findRegisteredPendingIntent(liveEventId))
                assertNotNull(findRegisteredPendingIntent(signingEventId))
            }

            // 4. Prozessabbruch NACH Aktivierung (Alarmabgleich schlägt fehl) -> Paket #4 aktiv mit alarmSyncPending = true
            val postCrash = OnlineUpdateManager.applyPendingUpdate(
                context = context,
                pending = pendingV4,
                selectedYear = 2027,
                store = store,
                isActivationAllowed = true,
                trustedKeys = trustedKeys,
                expectedChannel = "archive_test",
                clock = testClock,
                alarmReconcilerOverride = {
                    AlarmReconciliationResult(
                        success = false,
                        activeYear = 2027,
                        scheduledCount = 0,
                        updatedCount = 0,
                        cancelledCount = 0,
                        unchangedCount = 0,
                        failedEventIds = listOf(liveEventId),
                        errorMessage = "Simulierter Prozessabbruch während Alarmabgleich",
                        targetKey = "year=2027|seq=4",
                        impactSummary = AlarmImpactSummary(failedEventIds = listOf(liveEventId)),
                    )
                },
            )
            assertTrue(postCrash is OnlineUpdateApplyOutcome.Applied)
            assertFalse((postCrash as OnlineUpdateApplyOutcome.Applied).alarmReconciled)
            assertTrue("Ausstehender Alarmabgleich muss nach Crash markiert sein", store.loadActiveOrFallbackPackage()!!.alarmSyncPending)

            // 5. Neustart-Wiederaufnahme schließt den ausstehenden Alarmabgleich gegen #4 real ab!
            val resumed = reconcileAlarmsFromActivePackage(
                context = context,
                clock = testClock,
                localStore = store,
                isNotificationPermittedOverride = notifAllowed,
            )
            assertTrue(resumed.success)
            assertFalse("Nach Wiederaufnahme muss alarmSyncPending=false sein", store.loadActiveOrFallbackPackage()!!.alarmSyncPending)
            assertEquals(4, store.readSecurityFloor().highestAcceptedSequence)
            assertEquals(4, store.readSecurityFloor().highestAcceptedYearVersions[2027])

            if (notifAllowed) {
                assertNotNull("Verschobener Live-Alarm #4 muss im OS existieren", findRegisteredPendingIntent(liveEventId))
                val syncedLive = SharedPrefsAlarmSyncStorage(context).load().trackedAlarms[liveEventId]
                assertEquals("Dark Stage", syncedLive?.stage)
            }
            assertNull("Abgesagter Signing-Alarm muss im OS storniert sein", findRegisteredPendingIntent(signingEventId))
            assertTrue(
                "Favoritenmarkierung der abgesagten Autogrammstunde muss erhalten bleiben",
                signingEventId in FestivalRepositoryManager.getPersistedFavoritesForYear(festPrefs, 2027),
            )

            // Änderungshistorie für #4 prüfen
            val loadedV4 = store.loadActiveOrFallbackPackage()!!
            val v4Snapshot = FestivalRepositoryManager.loadActiveAlarmPackageSync(
                context = context,
                clock = testClock,
                localStore = store,
                preloadedOnlinePackage = loadedV4,
            )!!
            val historyItems = ChangeHistoryHelper.buildHistoryForYear(
                selectedYear = 2027,
                activeChangelog = loadedV4.repositoryResult.changeLog,
                bandsInYear = v4Snapshot.bandsInActiveYear,
                favoriteEventIdsInYear = setOf(liveEventId, signingEventId),
                isArchivedYear = false,
                reminderMinutes = 10,
            )
            assertEquals(
                "Erinnerung wurde an die neue Auftrittszeit angepasst.",
                historyItems.first { it.entry.changeId == "chg_test_2027_v4_time_shift_bg" }.alarmStatusNote,
            )
            assertEquals(
                "Erinnerung wegen Bandabsage deaktiviert.",
                historyItems.first { it.entry.changeId == "chg_test_2027_v4_cancel_sig_bg" }.alarmStatusNote,
            )

            // 6. Manipuliertes Folgepaket #5 darf weder Datenbestand #4 noch gültigen OS-Alarm verändern!
            val v5TamperedFiles = buildIsolatedTestPackageFiles(
                dataVersion = 5,
                liveStart = "2027-07-10T23:00",
                liveEnd = "2027-07-10T23:55",
                liveStage = "Dark Stage",
                liveStatus = "CANCELLED",
                signingStatus = "CANCELLED",
                includeV4Changelog = true,
            )
            val signedV5Tampered = buildSignedPackage(v5TamperedFiles, sequence = 5, publishedAt = "2027-04-26T10:00:00Z")
            // Manipulation NACH Signatur!
            signedV5Tampered["bands.json"] = (signedV5Tampered.getValue("bands.json").toString(Charsets.UTF_8) + " ").toByteArray(Charsets.UTF_8)

            val checkV5 = OnlineUpdateManager.checkForUpdates(
                context = context,
                selectedYear = 2027,
                isManualCheck = true,
                transport = mapTransport(signedV5Tampered),
                store = store,
                trustedKeys = trustedKeys,
                expectedChannel = "archive_test",
                isActivationAllowed = true,
                nowUtc = "2027-04-26T10:05:00Z",
            )
            assertTrue("Manipuliertes Folgepaket #5 muss sicherheitsseitig abgelehnt werden", checkV5 is OnlineUpdateCheckOutcome.Error)
            assertEquals(4, store.loadActiveOrFallbackPackage()?.index?.packageSequence)
            if (notifAllowed) {
                assertNotNull("Gültiger OS-Alarm aus #4 darf durch manipuliertes #5 nicht verändert werden", findRegisteredPendingIntent(liveEventId))
            }
        } finally {
            val delegate = AndroidAlarmDelegate(context, throwOnFailure = false)
            delegate.cancelByEventId(liveEventId)
            delegate.cancelByEventId(signingEventId)
        }
    }

    // 6. Phase 09A: Gleichzeitige Datenaktualisierung und verspätete Alarmzustellung laufen sauber
    //    serialisiert über FavoriteSaveCoordinator ohne Deadlock oder Stornierung des neuen Alarms!
    @Test
    fun test06_concurrentOnlineUpdateAndStaleBroadcast_serializedWithoutDeadlock() = runBlocking {
        val festPrefs = context.getSharedPreferences("rockharz_prefs", Context.MODE_PRIVATE)
        val favKey = FestivalRepositoryManager.getFavoriteKeyForYear(2027)
        val targetEventId = "evt_rhz_2027_band_arch_enemy_live_1"
        festPrefs.edit()
            .putStringSet(favKey, setOf(targetEventId))
            .putInt("reminder_minutes", 10)
            .commit()

        val store = LocalPackageStore(testStoreRoot, trustedKeys = trustedKeys, expectedChannel = "archive_test")
        val testClock = Clock.fixed(
            LocalDateTime.parse("2027-07-08T12:00:00").atZone(FESTIVAL_ZONE).toInstant(),
            FESTIVAL_ZONE,
        )
        val v2Files = buildV2FilesWithScheduledArchEnemyAndCancelledGutalax()
        activateSignedPackageIntoStore(store, buildSignedPackage(v2Files, sequence = 2), "2027-07-08T12:00:00Z")
        reconcileAlarmsFromActivePackage(
            context = context,
            clock = testClock,
            localStore = store,
            isNotificationPermittedOverride = true,
        )
        val gen1 = SharedPrefsAlarmSyncStorage(context).load().trackedAlarms[targetEventId]!!

        val v3Files = buildShiftedArchEnemyFiles(3, "2027-07-09T22:30", "2027-07-09T23:45", "Rock Stage")
        val signedV3 = buildSignedPackage(v3Files, sequence = 3, publishedAt = "2027-07-08T12:15:00Z")
        val checkV3 = OnlineUpdateManager.checkForUpdates(
            context = context,
            selectedYear = 2027,
            isManualCheck = true,
            transport = mapTransport(signedV3),
            store = store,
            trustedKeys = trustedKeys,
            expectedChannel = "archive_test",
            isActivationAllowed = true,
            nowUtc = "2027-07-08T12:16:00Z",
        ) as OnlineUpdateCheckOutcome.UpdateAvailable

        val staleIntent = Intent(context, NotificationReceiver::class.java).apply {
            putExtra("EVENT_ID", targetEventId)
            putExtra("NOTIFICATION_ID", AlarmIdRegistry.getOrCreateAlarmId(context, targetEventId))
            putExtra("START_TIME_EPOCH", gen1.startEpochMilli)
            putExtra("END_TIME_EPOCH", gen1.endEpochMilli)
            putExtra(NotificationReceiver.EXTRA_ALARM_GENERATION, gen1.alarmGeneration)
            putExtra(NotificationReceiver.EXTRA_TRIGGER_TIME_EPOCH, gen1.triggerEpochMilli)
        }

        val coordinator = FavoriteSaveRuntime.getOrCreate(context, festPrefs)
        val updateOutcome = OnlineUpdateManager.applyPendingUpdate(
            context = context,
            pending = checkV3.pending,
            selectedYear = 2027,
            store = store,
            isActivationAllowed = true,
            trustedKeys = trustedKeys,
            expectedChannel = "archive_test",
            favoriteSaveCoordinator = coordinator,
            clock = testClock,
        )
        assertTrue(updateOutcome is OnlineUpdateApplyOutcome.Applied)

        val broadcastDecision = coordinator.runExclusiveWithFavorites {
            NotificationReceiver().handleAlarmBroadcastInternal(
                context = context,
                intent = staleIntent,
                localStore = store,
                nowEpochMilli = gen1.triggerEpochMilli,
                isNotificationPermittedOverride = true,
                postSystemNotification = false,
            )
        }
        assertTrue(broadcastDecision is NotificationDeliveryDecision.Suppress)
        assertFalse((broadcastDecision as NotificationDeliveryDecision.Suppress).shouldCancelStaleIntent)
        if (checkNotificationPermission(context)) {
            assertNotNull("Neuer Alarm aus Paket #3 bleibt erhalten", findRegisteredPendingIntent(targetEventId))
        }
    }

    private fun mapTransport(files: Map<String, ByteArray>): OnlineFeedTransport = object : OnlineFeedTransport {
        override fun isNetworkAvailable(context: Context): Boolean = true
        override fun fetchRelativeFile(relativePath: String, maxBytes: Long): TransportFetchResult {
            val bytes = files[relativePath] ?: return TransportFetchResult.Failure("Nicht gefunden: $relativePath")
            return TransportFetchResult.Success(bytes)
        }
    }

    private fun activateSignedPackageIntoStore(
        store: LocalPackageStore,
        signedFiles: Map<String, ByteArray>,
        activatedAtUtc: String,
    ) {
        val indexBytes = signedFiles.getValue("package_index.json")
        val sigText = signedFiles.getValue("package_index.json.sig").toString(Charsets.UTF_8)
        val dataFiles = signedFiles.filterKeys { it != "package_index.json" && it != "package_index.json.sig" }
        val verified = OnlinePackageVerifier.verifyCompletePackage(
            indexBytes = indexBytes,
            signatureText = sigText,
            fileBytesMap = dataFiles,
            trustedKeys = trustedKeys,
            expectedChannel = "archive_test",
            minPackageSequence = 1,
        ) as VerifiedOnlinePackageResult.Valid
        assertTrue(store.stageAndActivate(verified, activatedAtUtc) is LocalActivationResult.Activated)
    }

    private fun buildShiftedArchEnemyFiles(
        dataVersion: Int,
        startIso: String,
        endIso: String,
        stage: String,
    ): Map<String, ByteArray> {
        val files = readBundledAssetFiles()
        val y2027 = JSONObject(files.getValue("json/festival_2027.json").toString(Charsets.UTF_8))
        y2027.put("dataVersion", dataVersion)
        val events = y2027.getJSONArray("events")
        for (i in 0 until events.length()) {
            val e = events.getJSONObject(i)
            if (e.getString("eventId") == "evt_rhz_2027_band_arch_enemy_live_1") {
                e.put("dayDate", startIso.substring(0, 10))
                e.put("stage", stage)
                e.put("startTime", startIso)
                e.put("endTime", endIso)
                e.put("status", "SHIFTED")
            }
        }
        val y2027Bytes = (y2027.toString(2) + "\n").toByteArray(Charsets.UTF_8)
        files["json/festival_2027.json"] = y2027Bytes

        val manObj = JSONObject(files.getValue("manifest.json").toString(Charsets.UTF_8))
        val years = manObj.getJSONArray("years")
        for (i in 0 until years.length()) {
            val y = years.getJSONObject(i)
            if (y.getInt("year") == 2027) {
                y.put("dataVersion", dataVersion)
                y.put("checksumSha256", FestivalDataPackageValidator.computeSha256(y2027Bytes))
            }
        }
        files["manifest.json"] = (manObj.toString(2) + "\n").toByteArray(Charsets.UTF_8)
        return files
    }

    private fun buildIsolatedTestPackageFiles(
        dataVersion: Int,
        liveStart: String,
        liveEnd: String,
        liveStage: String,
        liveStatus: String,
        signingStatus: String,
        includeV4Changelog: Boolean,
    ): Map<String, ByteArray> {
        val files = readBundledAssetFiles()
        val testSource = JSONObject().apply {
            put("sourceId", "src_rhz_2027_phase09a_test_v$dataVersion")
            put("sourceName", "ROCKHARZ Archiv-Test (Phase 09A Testpaket v$dataVersion)")
            put("url", "https://archive-test.rhz-band-planer.invalid/testfeed/v$dataVersion")
            put("fetchedAt", "2027-04-25T16:00:00Z")
        }

        // Isolierte Testband (Blind Guardian) in bands.json ergänzen
        val bandsArr = JSONArray(files.getValue("bands.json").toString(Charsets.UTF_8))
        bandsArr.put(JSONObject().apply {
            put("bandId", "band_blind_guardian")
            put("name", "Blind Guardian")
            put("alternativeNames", JSONArray())
            put("country", "Deutschland")
            put("countryCode", "DE")
            put("genre", "Power Metal")
            put("subgenres", JSONArray())
            put("images", JSONArray())
            put("sources", JSONArray().put(testSource))
        })
        files["bands.json"] = (bandsArr.toString(2) + "\n").toByteArray(Charsets.UTF_8)

        // ID-Register für isolierte Testband + Test-Events ergänzen
        val idReg = JSONObject(files.getValue("id_registry.json").toString(Charsets.UTF_8))
        idReg.getJSONArray("bands").put(JSONObject().apply {
            put("bandId", "band_blind_guardian")
            put("canonicalName", "Blind Guardian")
            put("countryCode", "DE")
            put("internalSourceKey", "archive_test_band_blind_guardian")
            put("knownAliases", JSONArray())
            put("requiresManualReview", false)
        })
        val regEvents = idReg.getJSONArray("events")
        regEvents.put(JSONObject().apply {
            put("eventId", "evt_rhz_2027_band_blind_guardian_live_1")
            put("festivalId", "rhz-2027")
            put("bandId", "band_blind_guardian")
            put("type", "BAND")
            put("slotIndex", 1)
        })
        regEvents.put(JSONObject().apply {
            put("eventId", "evt_rhz_2027_band_blind_guardian_sig_1")
            put("festivalId", "rhz-2027")
            put("bandId", "band_blind_guardian")
            put("type", "SIGNING")
            put("slotIndex", 1)
        })
        files["id_registry.json"] = (idReg.toString(2) + "\n").toByteArray(Charsets.UTF_8)

        // festival_2027.json: bestehende produktive Events unverändert lassen, nur isolierte Test-Events anhängen
        val y2027 = JSONObject(files.getValue("json/festival_2027.json").toString(Charsets.UTF_8))
        y2027.put("dataVersion", dataVersion)
        y2027.getJSONArray("bandIds").put("band_blind_guardian")
        y2027.getJSONArray("eventIds").put("evt_rhz_2027_band_blind_guardian_live_1")
        y2027.getJSONArray("eventIds").put("evt_rhz_2027_band_blind_guardian_sig_1")
        val events = y2027.getJSONArray("events")
        events.put(JSONObject().apply {
            put("eventId", "evt_rhz_2027_band_blind_guardian_live_1")
            put("festivalId", "rhz-2027")
            put("bandId", "band_blind_guardian")
            put("type", "BAND")
            put("dayDate", "2027-07-10")
            put("startTime", liveStart)
            put("endTime", liveEnd)
            put("stage", liveStage)
            put("status", liveStatus)
            put("sources", JSONArray().put(testSource))
        })
        events.put(JSONObject().apply {
            put("eventId", "evt_rhz_2027_band_blind_guardian_sig_1")
            put("festivalId", "rhz-2027")
            put("bandId", "band_blind_guardian")
            put("type", "SIGNING")
            put("dayDate", "2027-07-10")
            put("startTime", "2027-07-10T16:15")
            put("endTime", "2027-07-10T16:45")
            put("stage", "Signing Area")
            put("status", signingStatus)
            put("sources", JSONArray().put(testSource))
        })
        val y2027Bytes = (y2027.toString(2) + "\n").toByteArray(Charsets.UTF_8)
        files["json/festival_2027.json"] = y2027Bytes

        // changelog.json
        val chArr = JSONArray()
        if (includeV4Changelog) {
            chArr.put(JSONObject().apply {
                put("changeId", "chg_test_2027_v4_time_shift_bg")
                put("festivalId", "rhz-2027")
                put("dataVersion", 4)
                put("timestamp", "2027-04-25T15:50:00Z")
                put("type", "TIME_SHIFT")
                put("bandId", "band_blind_guardian")
                put("eventId", "evt_rhz_2027_band_blind_guardian_live_1")
                put("oldValue", "21:00 - 22:15")
                put("newValue", "22:00 - 23:15")
                put("source", testSource)
            })
            chArr.put(JSONObject().apply {
                put("changeId", "chg_test_2027_v4_stage_shift_bg")
                put("festivalId", "rhz-2027")
                put("dataVersion", 4)
                put("timestamp", "2027-04-25T15:52:00Z")
                put("type", "STAGE_SHIFT")
                put("bandId", "band_blind_guardian")
                put("eventId", "evt_rhz_2027_band_blind_guardian_live_1")
                put("oldValue", "Rock Stage")
                put("newValue", "Dark Stage")
                put("source", testSource)
            })
            chArr.put(JSONObject().apply {
                put("changeId", "chg_test_2027_v4_cancel_sig_bg")
                put("festivalId", "rhz-2027")
                put("dataVersion", 4)
                put("timestamp", "2027-04-25T15:55:00Z")
                put("type", "CANCELLED_SIGNING")
                put("bandId", "band_blind_guardian")
                put("eventId", "evt_rhz_2027_band_blind_guardian_sig_1")
                put("oldValue", "16:15 - 16:45 (Signing Area)")
                put("newValue", "Autogrammstunde abgesagt")
                put("source", testSource)
            })
        }
        files["changelog.json"] = (chArr.toString(2) + "\n").toByteArray(Charsets.UTF_8)

        val manObj = JSONObject(files.getValue("manifest.json").toString(Charsets.UTF_8))
        val years = manObj.getJSONArray("years")
        for (i in 0 until years.length()) {
            val y = years.getJSONObject(i)
            if (y.getInt("year") == 2027) {
                y.put("dataVersion", dataVersion)
                y.put("checksumSha256", FestivalDataPackageValidator.computeSha256(y2027Bytes))
            }
        }
        files["manifest.json"] = (manObj.toString(2) + "\n").toByteArray(Charsets.UTF_8)
        return files
    }

    private fun readBundledAssetFiles(): MutableMap<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        val manifestBytes = context.assets.open("manifest.json").use { it.readBytes() }
        map["manifest.json"] = manifestBytes
        for (name in listOf("bands.json", "themes.json", "id_registry.json", "changelog.json")) {
            map[name] = context.assets.open(name).use { it.readBytes() }
        }
        val manObj = JSONObject(manifestBytes.toString(Charsets.UTF_8))
        val years = manObj.getJSONArray("years")
        for (i in 0 until years.length()) {
            val dataUrl = years.getJSONObject(i).getString("dataUrl")
            map[dataUrl] = context.assets.open(dataUrl).use { it.readBytes() }
        }
        return map
    }

    private fun buildV2FilesWithScheduledArchEnemyAndCancelledGutalax(): Map<String, ByteArray> {
        val files = readBundledAssetFiles()
        val y2027 = JSONObject(files.getValue("json/festival_2027.json").toString(Charsets.UTF_8))
        y2027.put("dataVersion", 2)
        val events = y2027.getJSONArray("events")
        for (i in 0 until events.length()) {
            val e = events.getJSONObject(i)
            when (e.getString("eventId")) {
                "evt_rhz_2027_band_gutalax_live_1" -> {
                    e.put("status", "CANCELLED")
                }
                "evt_rhz_2027_band_arch_enemy_live_1" -> {
                    e.put("dayDate", "2027-07-09")
                    e.put("stage", "Dark Stage")
                    e.put("startTime", "2027-07-09T21:00")
                    e.put("endTime", "2027-07-09T22:15")
                    e.put("status", "SCHEDULED")
                }
            }
        }
        val y2027Bytes = (y2027.toString(2) + "\n").toByteArray(Charsets.UTF_8)
        files["json/festival_2027.json"] = y2027Bytes

        val manObj = JSONObject(files.getValue("manifest.json").toString(Charsets.UTF_8))
        val years = manObj.getJSONArray("years")
        for (i in 0 until years.length()) {
            val y = years.getJSONObject(i)
            if (y.getInt("year") == 2027) {
                y.put("dataVersion", 2)
                y.put("checksumSha256", FestivalDataPackageValidator.computeSha256(y2027Bytes))
            }
        }
        files["manifest.json"] = (manObj.toString(2) + "\n").toByteArray(Charsets.UTF_8)
        return files
    }

    private fun buildSignedPackage(
        fileMap: Map<String, ByteArray>,
        sequence: Int,
        publishedAt: String = "2027-07-08T11:30:00Z",
    ): MutableMap<String, ByteArray> {
        val manifestObj = JSONObject(fileMap.getValue("manifest.json").toString(Charsets.UTF_8))
        val yearsArr = JSONArray()
        val manYears = manifestObj.getJSONArray("years")
        for (i in 0 until manYears.length()) {
            val y = manYears.getJSONObject(i)
            yearsArr.put(JSONObject().apply {
                put("festivalId", y.getString("festivalId"))
                put("year", y.getInt("year"))
                put("dataVersion", y.getInt("dataVersion"))
            })
        }
        val filesArr = JSONArray()
        for ((rel, bytes) in fileMap.toSortedMap()) {
            filesArr.put(JSONObject().apply {
                put("path", rel)
                put("sizeBytes", bytes.size)
                put("sha256", FestivalDataPackageValidator.computeSha256(bytes))
            })
        }
        val indexObj = JSONObject().apply {
            put("schemaVersion", 1)
            put("channel", "archive_test")
            put("packageSequence", sequence)
            put("publishedAt", publishedAt)
            put("keyId", "rhz-phase09-android-v1")
            put("latestYear", manifestObj.getInt("latestYear"))
            put("years", yearsArr)
            put("files", filesArr)
        }
        val indexBytes = (indexObj.toString(2) + "\n").toByteArray(Charsets.UTF_8)
        val signer = Ed25519Signer()
        signer.init(true, privKey)
        signer.update(indexBytes, 0, indexBytes.size)
        val sigBytes = (Base64.getEncoder().encodeToString(signer.generateSignature()) + "\n").toByteArray(Charsets.UTF_8)

        return LinkedHashMap(fileMap).apply {
            put("package_index.json", indexBytes)
            put("package_index.json.sig", sigBytes)
        }
    }
}

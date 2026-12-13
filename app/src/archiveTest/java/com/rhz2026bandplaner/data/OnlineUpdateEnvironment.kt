package com.rhz2026bandplaner.data

import android.content.Context
import java.io.ByteArrayOutputStream

/**
 * Isolierte Testmodus-Konfiguration ausschließlich für den Build-Typ `archiveTest` (RHZ Archiv-Test).
 *
 * - Enthält AUSSCHLIESSLICH öffentliche Ed25519-Testschlüssel (niemals private Schlüssel, niemals Produktivschlüssel).
 * - Gelangt durch Gradle-SourceSet-Trennung (`src/archiveTest`) niemals in `debug` oder `release`.
 * - Simuliert realitätsnah signierte Online-Datenpakete aus `/online_test_feed/<szenario>/` inkl.
 *   Updates, Keine Updates, Schlüsselrotation, Manipulations-, Signatur- und Offline-Szenarien.
 */
object OnlineUpdateEnvironment {

    const val isOnlineActivationAllowed: Boolean = true
    const val isTestSimulationEnabled: Boolean = true
    const val expectedChannel: String = "archive_test"

    private const val PREFS_TEST_SCENARIO = "rhz_archive_test_online_scenario"
    private const val KEY_SCENARIO_ID = "selected_scenario_id"

    const val SCENARIO_UPDATE_V2 = "v2_update_available"
    const val SCENARIO_KEY_ROTATION_V3 = "v3_key_rotation"
    const val SCENARIO_ALARM_UPDATE_V4 = "v4_alarm_update"
    const val SCENARIO_BAND_PROFILES_V5 = "v5_band_profiles"
    const val SCENARIO_BAND_PROFILES_EDITORIAL_V6 = "v6_band_profiles_editorial"
    const val SCENARIO_BAND_PROFILES_RAUHBEIN_V7 = "v7_band_profiles_rauhbein"
    const val SCENARIO_NEW_BAND_SPOTIFY_V8 = "v8_new_band_spotify"
    const val SCENARIO_BAND_IMAGES_V9 = "v9_band_images"
    const val SCENARIO_BAND_IMAGES_VERIFIED_TIMESTAMPS_V10 = "v10_band_images_verified_timestamps"
    const val SCENARIO_MEDIA_SCALING_V11 = "v11_media_scaling_dedup"
    const val SCENARIO_NO_UPDATE_V1 = "v1_no_update"
    const val SCENARIO_TAMPERED_FILE = "v2_tampered_file"
    const val SCENARIO_INVALID_SIGNATURE = "v2_invalid_signature"
    const val SCENARIO_OFFLINE = "network_offline"

    val trustedBaseUrls: Set<String> = setOf(
        "https://archive-test.rhz-band-planer.invalid/online_test_feed/"
    )

    // Ausschließlich öffentliche Ed25519-Testschlüssel (strikt getrennt von zukünftigen Produktionsschlüsseln!)
    val trustedKeys: List<TrustedSigningKey> = listOf(
        TrustedSigningKey("rhz-archivetest-ed25519-v12", requireNotNull(OnlineUpdateEnvironment::class.java.getResource("/archive_test_v12.pub")).readText().trim(), "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v13", requireNotNull(OnlineUpdateEnvironment::class.java.getResource("/archive_test_v13.pub")).readText().trim(), "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey("rhz-archivetest-ed25519-v14", requireNotNull(OnlineUpdateEnvironment::class.java.getResource("/archive_test_v14.pub")).readText().trim(), "archive_test", KeyStatus.ACTIVE),
        TrustedSigningKey(
            keyId = "rhz-archivetest-ed25519-v1",
            publicKeyBase64 = "iZN5/Xv+oaY8krX9GxbiIRHhHbl8w9UNSBSjU9WEV0M=",
            channel = "archive_test",
            status = KeyStatus.ACTIVE,
        ),
        TrustedSigningKey(
            keyId = "rhz-archivetest-ed25519-v2",
            publicKeyBase64 = "z75ewwarT8/SieRyiycRSs1OL4TEtjZ/Paxe4XjEIz0=",
            channel = "archive_test",
            status = KeyStatus.ACTIVE,
        ),
        TrustedSigningKey(
            keyId = "rhz-archivetest-ed25519-v3",
            publicKeyBase64 = "FnFp9/KuyxW70aozKM45vNIsnxm9WzWhQcPcq6Qe3QE=",
            channel = "archive_test",
            status = KeyStatus.ACTIVE,
        ),
        TrustedSigningKey(
            keyId = "rhz-archivetest-ed25519-v4",
            publicKeyBase64 = "2jdpa1Ndc6K2f5oRhfouy42tCvIDj2tutbcq8YzMEiY=",
            channel = "archive_test",
            status = KeyStatus.ACTIVE,
        ),
        TrustedSigningKey(
            keyId = "rhz-archivetest-ed25519-v5",
            publicKeyBase64 = "1vOgsmr/C2TpLnfT9BZrdpk/FYzM3lBU1nezUZvewqQ=",
            channel = "archive_test",
            status = KeyStatus.ACTIVE,
        ),
        TrustedSigningKey(
            keyId = "rhz-archivetest-ed25519-v6",
            publicKeyBase64 = "QhYgq0++09TXkrtLC8PSrPL08Hc1TRpPtqLlT/As+eM=",
            channel = "archive_test",
            status = KeyStatus.ACTIVE,
        ),
        TrustedSigningKey(
            keyId = "rhz-archivetest-ed25519-v7",
            publicKeyBase64 = "xGH+DCcmWsSyLKCrB2wpG+u+3kovREgGuKBQL7V2VGM=",
            channel = "archive_test",
            status = KeyStatus.ACTIVE,
        ),
        TrustedSigningKey(
            keyId = "rhz-archivetest-ed25519-v8",
            publicKeyBase64 = "cY7fML672mgwdDLHobzSmm0WycJLGWyNelzr+1GUkH0=",
            channel = "archive_test",
            status = KeyStatus.ACTIVE,
        ),
        TrustedSigningKey(
            keyId = "rhz-archivetest-ed25519-v9",
            publicKeyBase64 = "ulGMeEGD6PcrfILp+oCwirS0grHmUzewXmOfNtTJ6S8=",
            channel = "archive_test",
            status = KeyStatus.ACTIVE,
        ),
        TrustedSigningKey(
            keyId = "rhz-archivetest-ed25519-v10",
            publicKeyBase64 = "m+y2FTabmjxn62Lz0MlHPmEKe4nk7X3K6gAPZaYtrnU=",
            channel = "archive_test",
            status = KeyStatus.ACTIVE,
        ),
    )

    fun getAvailableTestScenarios(): List<Pair<String, String>> = listOf(
        SCENARIO_UPDATE_V2 to "Simuliertes Update v2 (Neue Band, Absage, Ersatzband, Zeit-/Bühnenwechsel, Signings)",
        SCENARIO_KEY_ROTATION_V3 to "Folge-Update v3 mit Schlüsselwechsel (Key v2, Sodom-Spielzeit bestätigt)",
        SCENARIO_ALARM_UPDATE_V4 to "Folge-Update v4 (Alarm-Nachführung: Blind Guardian verschoben/Dark Stage, Signing abgesagt)",
        SCENARIO_BAND_PROFILES_V5 to "Folge-Update v5 (Phase 09B: Vollständige Bandprofile 2025–2027 & 164 verifizierte Spotify-Links)",
        SCENARIO_BAND_PROFILES_EDITORIAL_V6 to "Folge-Update v6 (Phase 09B Korrekturlauf: Coppelius 1997, 6 Gründungsjahre & Besetzungen bereinigt)",
        SCENARIO_BAND_PROFILES_RAUHBEIN_V7 to "Folge-Update v7 (Phase 09B Nachlauf: Rauhbein 2021 bestätigt & Projektbeginn 2019 dokumentiert)",
        SCENARIO_NEW_BAND_SPOTIFY_V8 to "Folge-Update v8 (Phase 09C: Neue Band Sabaton mit geprüftem Profil & dynamischem Spotify-Link ohne feste App-Liste)",
        SCENARIO_BAND_IMAGES_V9 to "Folge-Update v9 (Phase 09D: 12 geprüfte Bandfotos inkl. Sabaton neu, Accept v2 aktualisiert & unfreigegebenes Bild isoliert)",
        SCENARIO_BAND_IMAGES_VERIFIED_TIMESTAMPS_V10 to "Folge-Update v10 (Phase 09D Korrekturlauf: Alle 12 Paket-Bandfotos mit nachverifizierten echten UTC-Prüfzeitstempeln)",
        "v12_reviewed_media" to "Folge-Update #12 – geprüfte Bandbilder 2026 und 2027",
        "v13_reviewed_media" to "Folge-Update #13 – geprüfte Bandbilder 2026 und 2027",
        "v14_reviewed_media" to "Folge-Update #14 – geprüfte Bandbilder 2026 und 2027",
        SCENARIO_MEDIA_SCALING_V11 to "Folge-Update v11 (Phase 09E: Skalierbare Medienarchitektur, media_blobs-Deduplizierung & 0-Byte-Bildwiederverwendung)",
        SCENARIO_NO_UPDATE_V1 to "Kein Update verfügbar (v1 entspricht Basisstand / Downgrade nach v2)",
        SCENARIO_TAMPERED_FILE to "Manipuliertes Paket (bands.json verändert -> muss abgelehnt werden)",
        SCENARIO_INVALID_SIGNATURE to "Ungültige Ed25519-Signatur (muss abgelehnt werden)",
        SCENARIO_OFFLINE to "Offline-Modus simulieren (keine Internetverbindung)",
    )

    fun getSelectedTestScenario(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_TEST_SCENARIO, Context.MODE_PRIVATE)
        return prefs.getString(KEY_SCENARIO_ID, SCENARIO_UPDATE_V2) ?: SCENARIO_UPDATE_V2
    }

    fun setSelectedTestScenario(context: Context, scenarioId: String) {
        val prefs = context.getSharedPreferences(PREFS_TEST_SCENARIO, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_SCENARIO_ID, scenarioId).commit()
    }

    fun createTransport(context: Context): OnlineFeedTransport {
        return ArchiveTestSimulatedTransport(getSelectedTestScenario(context))
    }

    fun createTransportForScenario(scenarioId: String): OnlineFeedTransport {
        return ArchiveTestSimulatedTransport(scenarioId)
    }

    private class ArchiveTestSimulatedTransport(
        private val scenarioId: String,
    ) : OnlineFeedTransport {

        override fun isNetworkAvailable(context: Context): Boolean {
            return scenarioId != SCENARIO_OFFLINE
        }

        override fun fetchRelativeFile(relativePath: String, maxBytes: Long): TransportFetchResult {
            if (scenarioId == SCENARIO_OFFLINE) {
                return TransportFetchResult.Offline("Offline-Testmodus aktiv – keine Internetverbindung.")
            }
            if (!SignedPackageIndexParser.isSafePackageRelativePath(relativePath)) {
                return TransportFetchResult.Failure("Unzulässiger Pfad im Testfeed: '$relativePath'.")
            }

            val resourcePath = "/online_test_feed/$scenarioId/$relativePath"
            val stream = javaClass.getResourceAsStream(resourcePath)
                ?: return TransportFetchResult.Failure("Testfeed-Datei nicht gefunden: '$resourcePath'.")

            return try {
                val bytes = stream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0L
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        total += read
                        if (total > maxBytes) {
                            return TransportFetchResult.Failure("Testfeed-Datei '$relativePath' überschreitet Größenlimit ($maxBytes Bytes).")
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                }
                TransportFetchResult.Success(bytes)
            } catch (e: Exception) {
                TransportFetchResult.Failure("Lesefehler im Testfeed für '$relativePath': ${e.message}")
            }
        }
    }
}

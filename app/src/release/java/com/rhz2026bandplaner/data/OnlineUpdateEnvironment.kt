package com.rhz2026bandplaner.data

import android.content.Context

/**
 * Produktive Online-Update-Konfiguration (Release-Build).
 *
 * Sicherheits- & Freigabegrenzen (Phase 08/09):
 * - KEINE Testdaten, KEINE Testschlüssel, KEINE Testendpunkte.
 * - Produktive Online-Aktivierung bleibt bis zum Abschluss der Sicherheits-, Kompatibilitäts-
 *   und Beta-Freigabeprüfungen (u. a. Python 3.12, Android API 26, Produktionsschlüssel) gesperrt.
 * - Ausschließlich vertrauenswürdiger HTTPS-Endpunkt (GitHub Pages) vorbereitet.
 */
object OnlineUpdateEnvironment {

    const val isOnlineActivationAllowed: Boolean = false
    const val isTestSimulationEnabled: Boolean = false
    const val expectedChannel: String = "production"

    val trustedBaseUrls: Set<String> = setOf(
        "https://schibby0815.github.io/RHZ2026-Band-Planer/data/"
    )

    // Produktive öffentliche Ed25519-Signaturprüfschlüssel werden erst bei separater Produktivfreigabe hinterlegt.
    val trustedKeys: List<TrustedSigningKey> = emptyList()

    fun createTransport(context: Context): OnlineFeedTransport {
        return SafeOnlineHttpClient(
            baseUrl = trustedBaseUrls.first(),
            trustedBaseUrls = trustedBaseUrls,
        )
    }

    fun getAvailableTestScenarios(): List<Pair<String, String>> = emptyList()
    fun getSelectedTestScenario(context: Context): String = ""
    fun setSelectedTestScenario(context: Context, scenarioId: String) = Unit
}

package com.rhz2026bandplaner.data

import android.content.Context

/**
 * Produktive Online-Update-Konfiguration (Release-Build).
 *
 * Sicherheits- & Freigabegrenzen (Phase 08):
 * - KEINE Testdaten, KEINE Testschlüssel, KEINE Testendpunkte.
 * - Produktive Online-Aktivierung bleibt bis zur sicheren Alarm-Nachführung in Phase 09 gesperrt.
 * - Ausschließlich vertrauenswürdiger HTTPS-Endpunkt (GitHub Pages) vorbereitet.
 */
object OnlineUpdateEnvironment {

    const val isOnlineActivationAllowed: Boolean = false
    const val isTestSimulationEnabled: Boolean = false
    const val expectedChannel: String = "production"

    val trustedBaseUrls: Set<String> = setOf(
        "https://schibby0815.github.io/RHZ2026-Band-Planer/data/"
    )

    // Produktive öffentliche Ed25519-Signaturprüfschlüssel werden erst bei Freigabe ab Phase 09 hinterlegt.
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

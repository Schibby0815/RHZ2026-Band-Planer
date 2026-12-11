package com.rhz2026bandplaner.data

import android.content.Context

/**
 * Standard-Debug-Konfiguration (keine Archiv-Testdaten, keine Testschlüssel).
 *
 * Produktive Online-Aktivierung bleibt wie im Release-Build bis zum Abschluss der
 * Sicherheits-, Kompatibilitäts- und Beta-Freigabeprüfungen strikt gesperrt.
 */
object OnlineUpdateEnvironment {

    const val isOnlineActivationAllowed: Boolean = false
    const val isTestSimulationEnabled: Boolean = false
    const val expectedChannel: String = "production"

    val trustedBaseUrls: Set<String> = setOf(
        "https://schibby0815.github.io/RHZ2026-Band-Planer/data/"
    )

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

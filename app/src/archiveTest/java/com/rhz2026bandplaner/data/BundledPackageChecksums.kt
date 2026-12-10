package com.rhz2026bandplaner.data

import java.util.Collections

/**
 * Fest hinterlegter, unveränderlicher Soll-Prüfsummenbestand für die gebündelten Assets der Archiv-Testvariante.
 */
object BundledPackageChecksums {

    const val EXPECTED_MANIFEST_SHA256: String = "56c86493c02bf0a17aa3e98119b4edd209b46f39a9d9e96c975616e468cf5641"

    val EXPECTED_CHECKSUMS: Map<String, String> = Collections.unmodifiableMap(
        mapOf(
            "manifest.json" to EXPECTED_MANIFEST_SHA256,
            "bands.json" to "746146ff03372315d5cd004321879ddeb375267a947ca787087081a4c235ffd4",
            "id_registry.json" to "379ecfaf12223deec89dc8988fd269502322c91114b12697596ca69f5c689ad1",
            "themes.json" to "ef3d40278a90badb79992a4b38907e9e27cf60543f8f7212878ae563c653019e",
            "changelog.json" to "4f53cda18c2baa0c0354bb5f9a3ecbe5ed12ab4d8e11ba873c2f11161202b945",
            "json/festival_2025.json" to "56cce907e00dd562f5cfae9061bff3e9dc4aaf33fbdb836a85bd594346e5b7ae",
            "json/festival_2026.json" to "eef4bd2845b5c8f636ff7d9855658b943d7f0060e97c06b03e1a2213f6b6467a"
        )
    )
}

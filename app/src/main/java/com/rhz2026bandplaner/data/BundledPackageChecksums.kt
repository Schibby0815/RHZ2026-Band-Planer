package com.rhz2026bandplaner.data

import java.util.Collections

/**
 * Fest hinterlegter, unveränderlicher Soll-Prüfsummenbestand für die gebündelten Produktiv-Assets.
 * Ermöglicht eine vom Ladevorgang unabhängige Integritätsprüfung aller Paketdateien.
 */
object BundledPackageChecksums {

    const val EXPECTED_MANIFEST_SHA256: String = "746c16680392c01f49411e6718f7bd59b817ae33ee51d769ce9b35c2dcbba79d"

    private val CHECKSUMS_MAP: Map<String, String> = mapOf(
        "manifest.json" to EXPECTED_MANIFEST_SHA256,
        "bands.json" to "94989a0d9cd566110b1c3c16f4041480e32ba2f7b2112d0f792ff5c94823c0e3",
        "id_registry.json" to "eae409fac2407485e2a83a94ef5c7a9e009915e3023b977c5dbc7899380c4ce9",
        "themes.json" to "ef3d40278a90badb79992a4b38907e9e27cf60543f8f7212878ae563c653019e",
        "changelog.json" to "4f53cda18c2baa0c0354bb5f9a3ecbe5ed12ab4d8e11ba873c2f11161202b945",
        "json/festival_2026.json" to "eef4bd2845b5c8f636ff7d9855658b943d7f0060e97c06b03e1a2213f6b6467a"
    )

    val EXPECTED_CHECKSUMS: Map<String, String> = Collections.unmodifiableMap(CHECKSUMS_MAP)
}

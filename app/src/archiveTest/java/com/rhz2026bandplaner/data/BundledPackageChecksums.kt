package com.rhz2026bandplaner.data

import java.util.Collections

/**
 * Fest hinterlegter, unveränderlicher Soll-Prüfsummenbestand für die gebündelten Assets der Archiv-Testvariante.
 */
object BundledPackageChecksums {

    const val EXPECTED_MANIFEST_SHA256: String = "46ca616d4c373c49b01a72a5eec6a44f8243796d68da92f60d29949cef0f1558"

    val EXPECTED_CHECKSUMS: Map<String, String> = Collections.unmodifiableMap(
        mapOf(
            "manifest.json" to EXPECTED_MANIFEST_SHA256,
            "bands.json" to "ff448e2fb0bf850317bde7f2154d5ecdd67f5abc25324ea7f0edcfb6ba344a0f",
            "id_registry.json" to "443293d3602e15713fec24d026264a8d8ac3a2701c5d1738ef1c14d9bf736b15",
            "themes.json" to "ef3d40278a90badb79992a4b38907e9e27cf60543f8f7212878ae563c653019e",
            "changelog.json" to "4f53cda18c2baa0c0354bb5f9a3ecbe5ed12ab4d8e11ba873c2f11161202b945",
            "json/festival_2025.json" to "56cce907e00dd562f5cfae9061bff3e9dc4aaf33fbdb836a85bd594346e5b7ae",
            "json/festival_2026.json" to "2b05cf32e835b4f8ad54525ae875564fa8e8cc7031c093f9d375e0772e02200d",
            "json/festival_2027.json" to "03e12c3f833b237bc6c0fa31abc503af2055d693d2c678dfe2c0325f3df0139a"
        )
    )
}

package com.rhz2026bandplaner.data

import java.util.Collections

/**
 * Fest hinterlegter, unveränderlicher Soll-Prüfsummenbestand für die gebündelten Produktiv-Assets (Debug & Release).
 */
object BundledPackageChecksums {

    const val EXPECTED_MANIFEST_SHA256: String = "6beb1d98b2ca669d7b719a3fc15b903d9a5a401ac48238359165b41f7f170750"

    val EXPECTED_CHECKSUMS: Map<String, String> = Collections.unmodifiableMap(
        mapOf(
            "manifest.json" to EXPECTED_MANIFEST_SHA256,
            "bands.json" to "9acdc77dbe3b196bb8983f81fb70616a16b127cb19949fae9e47dd7c9ee2fcc9",
            "id_registry.json" to "c430f5d0ea37218a30ed161311727c725e76ac71d19679ce85d729b56f46c1fe",
            "themes.json" to "ef3d40278a90badb79992a4b38907e9e27cf60543f8f7212878ae563c653019e",
            "changelog.json" to "4f53cda18c2baa0c0354bb5f9a3ecbe5ed12ab4d8e11ba873c2f11161202b945",
            "json/festival_2026.json" to "2b05cf32e835b4f8ad54525ae875564fa8e8cc7031c093f9d375e0772e02200d",
            "json/festival_2027.json" to "03e12c3f833b237bc6c0fa31abc503af2055d693d2c678dfe2c0325f3df0139a"
        )
    )
}

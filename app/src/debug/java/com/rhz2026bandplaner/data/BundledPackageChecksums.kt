package com.rhz2026bandplaner.data

import java.util.Collections

/**
 * Fest hinterlegter, unveränderlicher Soll-Prüfsummenbestand für die gebündelten Produktiv-Assets (Debug & Release).
 */
object BundledPackageChecksums {

    const val EXPECTED_MANIFEST_SHA256: String = "e63faa25fe4cf196a2fb0245c45fb99bb50b016f871e770825868a44780e1944"

    val EXPECTED_CHECKSUMS: Map<String, String> = Collections.unmodifiableMap(
        mapOf(
            "manifest.json" to EXPECTED_MANIFEST_SHA256,
            "bands.json" to "0247fb5b4b75d26ee7c95c29bc539891f4c9abef6d7e0d5cb48fd93a7734f5ff",
            "id_registry.json" to "c430f5d0ea37218a30ed161311727c725e76ac71d19679ce85d729b56f46c1fe",
            "themes.json" to "ef3d40278a90badb79992a4b38907e9e27cf60543f8f7212878ae563c653019e",
            "changelog.json" to "4f53cda18c2baa0c0354bb5f9a3ecbe5ed12ab4d8e11ba873c2f11161202b945",
            "json/festival_2026.json" to "2b05cf32e835b4f8ad54525ae875564fa8e8cc7031c093f9d375e0772e02200d",
            "json/festival_2027.json" to "a96edf1c11fcf21a629652d2f9c420782fcfa027aa7070ec277b76ce32075c54"
        )
    )
}

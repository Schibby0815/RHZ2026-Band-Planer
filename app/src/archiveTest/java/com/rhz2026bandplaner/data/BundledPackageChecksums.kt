package com.rhz2026bandplaner.data

import java.util.Collections

/**
 * Fest hinterlegter, unveränderlicher Soll-Prüfsummenbestand für die gebündelten Assets der Archiv-Testvariante.
 */
object BundledPackageChecksums {

    const val EXPECTED_MANIFEST_SHA256: String = "359aa10701744f39b21e29fb6549d9d170a5882ec342b8a78e7bbfb17027b8ba"

    val EXPECTED_CHECKSUMS: Map<String, String> = Collections.unmodifiableMap(
        mapOf(
            "manifest.json" to EXPECTED_MANIFEST_SHA256,
            "bands.json" to "28381705e85ab21b247faaf8d2fa3a061eed758c755799b2f4aaba662e3883e8",
            "id_registry.json" to "56156d5117a3a9b131da390c219790b01406f93b40416f7b2f7a6c3eb80a46a8",
            "themes.json" to "ef3d40278a90badb79992a4b38907e9e27cf60543f8f7212878ae563c653019e",
            "changelog.json" to "4f53cda18c2baa0c0354bb5f9a3ecbe5ed12ab4d8e11ba873c2f11161202b945",
            "json/festival_2025.json" to "56cce907e00dd562f5cfae9061bff3e9dc4aaf33fbdb836a85bd594346e5b7ae",
            "json/festival_2026.json" to "2b05cf32e835b4f8ad54525ae875564fa8e8cc7031c093f9d375e0772e02200d",
            "json/festival_2027.json" to "a96edf1c11fcf21a629652d2f9c420782fcfa027aa7070ec277b76ce32075c54"
        )
    )
}

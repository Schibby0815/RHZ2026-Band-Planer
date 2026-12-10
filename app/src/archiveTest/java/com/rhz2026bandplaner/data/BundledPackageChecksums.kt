package com.rhz2026bandplaner.data

import java.util.Collections

/**
 * Fest hinterlegter, unveränderlicher Soll-Prüfsummenbestand für die gebündelten Assets der Archiv-Testvariante.
 */
object BundledPackageChecksums {

    const val EXPECTED_MANIFEST_SHA256: String = "24569b450bde5dd3b484db08b7d4a812900009e11ac20670fe28c7fb0af66fc1"

    val EXPECTED_CHECKSUMS: Map<String, String> = Collections.unmodifiableMap(
        mapOf(
            "manifest.json" to EXPECTED_MANIFEST_SHA256,
            "bands.json" to "28381705e85ab21b247faaf8d2fa3a061eed758c755799b2f4aaba662e3883e8",
            "id_registry.json" to "56156d5117a3a9b131da390c219790b01406f93b40416f7b2f7a6c3eb80a46a8",
            "themes.json" to "893c1cbf5a8684116135a759ae15522ac5e9c2ca7d3ca544e9e35ebc6f4fef86",
            "changelog.json" to "4f53cda18c2baa0c0354bb5f9a3ecbe5ed12ab4d8e11ba873c2f11161202b945",
            "json/festival_2025.json" to "15b9db17546d6f5559ce459801ac82f2773a41dfd3f439fbe7cabfa1bb72fa46",
            "json/festival_2026.json" to "2b05cf32e835b4f8ad54525ae875564fa8e8cc7031c093f9d375e0772e02200d",
            "json/festival_2027.json" to "65cdcbd4bc89a450894ae538c95d87f007d74e21672171ec2b59a3aaee89ae03"
        )
    )
}

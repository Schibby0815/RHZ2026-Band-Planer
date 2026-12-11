package com.rhz2026bandplaner.data

import java.util.Collections

/**
 * Fest hinterlegter, unveränderlicher Soll-Prüfsummenbestand für die gebündelten Produktiv-Assets (Debug & Release).
 */
object BundledPackageChecksums {

    const val EXPECTED_MANIFEST_SHA256: String = "ce6d13106664d314f221feca94931535225522a216bbc8b5880c02698abae1b5"

    val EXPECTED_CHECKSUMS: Map<String, String> = Collections.unmodifiableMap(
        mapOf(
            "manifest.json" to EXPECTED_MANIFEST_SHA256,
            "bands.json" to "a40b799d69ddad75ca57b5897b6d06e37e41ec2f51d758385539332915488c50",
            "id_registry.json" to "c430f5d0ea37218a30ed161311727c725e76ac71d19679ce85d729b56f46c1fe",
            "themes.json" to "e3f5cb7babc6669646655720212897edb754fb482b18919f4921ab06f40880e3",
            "changelog.json" to "4f53cda18c2baa0c0354bb5f9a3ecbe5ed12ab4d8e11ba873c2f11161202b945",
            "json/festival_2026.json" to "2b05cf32e835b4f8ad54525ae875564fa8e8cc7031c093f9d375e0772e02200d",
            "json/festival_2027.json" to "65cdcbd4bc89a450894ae538c95d87f007d74e21672171ec2b59a3aaee89ae03"
        )
    )
}

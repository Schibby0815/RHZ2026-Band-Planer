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
            "bands.json" to "bdbf9f9cd84fe618043e3cda2e6388b1894a79849c885ebf31e560a7726ee758",
            "id_registry.json" to "c430f5d0ea37218a30ed161311727c725e76ac71d19679ce85d729b56f46c1fe",
            "themes.json" to "e3f5cb7babc6669646655720212897edb754fb482b18919f4921ab06f40880e3",
            "changelog.json" to "4f53cda18c2baa0c0354bb5f9a3ecbe5ed12ab4d8e11ba873c2f11161202b945",
            "json/festival_2026.json" to "2b05cf32e835b4f8ad54525ae875564fa8e8cc7031c093f9d375e0772e02200d",
            "json/festival_2027.json" to "65cdcbd4bc89a450894ae538c95d87f007d74e21672171ec2b59a3aaee89ae03",
            "band_images/img_accept_wacken_2024_v1.jpg" to "1622df9bbd1a3f6ef0b99b5fcaf9add12b2d8b32ea95e9afa4db213b38d39e6a",
            "band_images/img_arch_enemy_reload_2026.jpg" to "93a2c1c46fa0b84d5fae13e52ae9971088b50d3c7fbb60e793facc048041a221",
            "band_images/img_coppelius_wgt_2013.jpg" to "8ec57a9502b8b0b4fdd143e3151b5c5a5582490e3c9ea2931bbd4ec9c3dd8379",
            "band_images/img_doro_norway_2009.jpg" to "b9d88b6240da4c829a43413ea7b6e7c2c70be73f223e17f0c5f973a86948ec0c",
            "band_images/img_feuerschwanz_wacken_2024.jpg" to "2a5b0f6c12fac9775575259bd19a5e851c8aeb17c13404c48b9b946f2945b932",
            "band_images/img_gutalax_orto_2019.jpg" to "95d527ee9556daa3eb5e2f9c67a465e754b3cf3808da41a5e9ccf885b56e427b",
            "band_images/img_heavysaurus_live_2026.jpg" to "1364631d4b476bce2969405059893591b0770ee03579fde9c5ca75a525ea931f",
            "band_images/img_kreator_tuska_2013.jpg" to "9d6d5b051f13ed0d9faffc43e3ccd28aff5afa733ba30ad3e0409f3677945c82",
        )
    )
}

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
            "bands.json" to "a6b7c256dbdd291e8c804cda8c51990451629bea26ef9991603134c573eeea31",
            "id_registry.json" to "56156d5117a3a9b131da390c219790b01406f93b40416f7b2f7a6c3eb80a46a8",
            "themes.json" to "893c1cbf5a8684116135a759ae15522ac5e9c2ca7d3ca544e9e35ebc6f4fef86",
            "changelog.json" to "4f53cda18c2baa0c0354bb5f9a3ecbe5ed12ab4d8e11ba873c2f11161202b945",
            "json/festival_2025.json" to "15b9db17546d6f5559ce459801ac82f2773a41dfd3f439fbe7cabfa1bb72fa46",
            "json/festival_2026.json" to "2b05cf32e835b4f8ad54525ae875564fa8e8cc7031c093f9d375e0772e02200d",
            "json/festival_2027.json" to "65cdcbd4bc89a450894ae538c95d87f007d74e21672171ec2b59a3aaee89ae03",
            "band_images/img_accept_wacken_2024_v1.jpg" to "1622df9bbd1a3f6ef0b99b5fcaf9add12b2d8b32ea95e9afa4db213b38d39e6a",
            "band_images/img_aephanemer_2023.jpg" to "e9830af2ee56651aa190bb43e0d84f31ac8fe692c63b4ee50f93505963f764b2",
            "band_images/img_apocalyptica_rockhal_2024.jpg" to "31ccec6128d598f01918b9043218ef93955ce6905e446549e2f866a6eb429d79",
            "band_images/img_arch_enemy_reload_2026.jpg" to "93a2c1c46fa0b84d5fae13e52ae9971088b50d3c7fbb60e793facc048041a221",
            "band_images/img_coppelius_wgt_2013.jpg" to "8ec57a9502b8b0b4fdd143e3151b5c5a5582490e3c9ea2931bbd4ec9c3dd8379",
            "band_images/img_doro_norway_2009.jpg" to "b9d88b6240da4c829a43413ea7b6e7c2c70be73f223e17f0c5f973a86948ec0c",
            "band_images/img_feuerschwanz_wacken_2024.jpg" to "2a5b0f6c12fac9775575259bd19a5e851c8aeb17c13404c48b9b946f2945b932",
            "band_images/img_gutalax_orto_2019.jpg" to "95d527ee9556daa3eb5e2f9c67a465e754b3cf3808da41a5e9ccf885b56e427b",
            "band_images/img_heavysaurus_live_2026.jpg" to "1364631d4b476bce2969405059893591b0770ee03579fde9c5ca75a525ea931f",
            "band_images/img_kreator_tuska_2013.jpg" to "9d6d5b051f13ed0d9faffc43e3ccd28aff5afa733ba30ad3e0409f3677945c82",
            "band_images/img_powerwolf_wacken_2026.jpg" to "7696d39ab358580d00bc875737f4f1588558ffd7676a932eb13b4eccc0b2910d",
        )
    )
}

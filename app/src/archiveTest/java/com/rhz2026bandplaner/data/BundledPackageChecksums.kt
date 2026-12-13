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
            "bands.json" to "d43c5f5d1d5a88acf43ebde86d340bbf5edf7bb98f00e3d806de1a6da290d64b",
            "band_images/img_annisokay_commons_2026.jpg" to "9d1d5d2dd90c690b724ce82167e36df71d507d329ed72b0ccb22308cf7560461",
            "band_images/img_necrotted_commons_2025.jpg" to "641812ba44f6a12e3e863b8683ace1475e0562b577139f73fe2eb0f039ddc1f1",
            "band_images/img_alestorm_commons_2017.jpg" to "db6b72650377004e85f6ddb81003e40ad4efb00941b9870b28db92da67d0691c",
            "band_images/img_amon_amarth_commons_2011.jpg" to "9c1de5ae1d2798f85679f261d5c6e0f6088236bce73054bdf068b45c2e8daa0c",
            "band_images/img_angelus_apatrida_commons_2027.jpg" to "4c425bf62a2e82252bad50611c12b6e913c8ae3de87b0c4401abf84487384d82",
            "band_images/img_artillery_commons_2008.jpg" to "ac6e84d576bf2997d2ba0497e465ce97aa7c479a78f864d2f91437763ff37765",
            "band_images/img_beast_in_black_commons_2026.jpg" to "6d5bac5f1a549d9ed32e9d39dd45f9f2879b876feaef2c2c7c425e02c13bd45c",
            "band_images/img_betontod_commons_2011.jpg" to "f7e0bda17c181746a1957d6ff443150d1ec8e5b98ef36288341c72b5ee4ff9f3",
            "band_images/img_burning_witches_commons_2019.jpg" to "127c3212897e59968eb4b6f4225c6db08e0196e63eb91bbb1f8747733abac6db",
            "band_images/img_drone_commons_2015.png" to "0734658e99e32a13b3591006a6518f4c42b4231360ab02531fd16ae65b3aa246",
            "band_images/img_eisbrecher_commons_2012.jpg" to "9b9579d42a404a154ef0886729e16f46c13f4619f09fc40e57efc032d6333664",
            "band_images/img_emperor_commons_2024.jpg" to "af3b947567c3025ff2bf3b90ba8961a32b1f1ab9b902526952fa156574de9961",
            "band_images/img_final_cry_commons_2026.jpg" to "0045c3417ed1f21f08ac66e1c2055951246f0021777350c4d7a5d49d1697f4aa",
            "band_images/img_finntroll_commons_2026.jpg" to "6418bc37d0b5b56169afaa670ac59697da125ba78b31a955f0a0e43286acd76f",
            "band_images/img_gwar_commons_2008.jpg" to "98d220c0a387232d811a428dd632dc8ff8163a9be0580f8c813926169652e58d",
            "band_images/img_h_ndgemeng_commons_2026.jpg" to "8df6f12665255da4a2cb55e1616bd7f35fb2a9d7106ae48d3ec8af0f93dff41d",
            "band_images/img_hagane_commons_2026.jpg" to "9e1a54567408226452382ee3c9e922cf6856bb220c7b78a8772be1ed5f4e8fb7",
            "band_images/img_haggefugg_commons_2022.jpg" to "d44798964ce9372d9dd1d636f1202edd5affa7d5b834156e20a1eaab735e3149",
            "band_images/img_helloween_commons_2026.jpg" to "700f00e7d6599942aad6f3a7abb3b301f0d79f8a1132e0670f647844c7f60688",
            "band_images/img_jinjer_commons_2027.jpg" to "e2b6ae70292918c8d992f6c105f2ed7584cb486cabcc6ea5b08a801c692389e5",
            "band_images/img_knorkator_commons_2011.jpg" to "93c05ba3b2f51f90c1d7780acc25722ab15879f9c34548c1de6a262f4aab566d",
            "band_images/img_korpiklaani_commons_2013.jpg" to "a440aa555096f05359205c524092e2eb8ce9287c67da953e06fe7aca1d4ae683",
            "band_images/img_mixed_up_everything_commons_2019.png" to "71fda3c8840eeec4658707d59c49ba43f88a376e35517186d9404d656cf969c9",
            "band_images/img_myrath_commons_2027.jpg" to "beb3d292f9c4d45cd5bfa3eb031b322fc27a8eb150b1676e4ff564fa9d52c00a",
            "band_images/img_orbit_culture_commons_2027.jpg" to "81f5e45f2b8111ed7beb7f515b259c1825daba0820104e8442c9448031c97dfc",
            "band_images/img_sety_ursails_commons_2022.jpg" to "d2b1089f38b35e006a632b7310c8782c68f7254bb6d8dc93e1ddeed195ea9c5c",
            "band_images/img_sk_ld_commons_2027.jpg" to "36beb85de8819ca3684f863f082ee8077a31af101f1365d7b1d23e8507f51ace",
            "band_images/img_soen_commons_2026.jpg" to "cd5d3dac693ce1479cd2a942f5c6fbc6289b6361393ecd1d630aa7ec93843145",
            "band_images/img_stahlmann_commons_2026.jpg" to "fcb23b454efc06f40c70455883bdbedd564c166c1a7f97863d44cb136004a9ed",
            "band_images/img_storm_seeker_commons_2019.jpg" to "710a64a95c4bb6eda5ecba6e18b303189a53a2fd775db5a3d178f7893937dcf1",
            "band_images/img_subway_to_sally_commons_2009.jpg" to "76c81eba837933c403f33999febddafabb583c2f7e9a6178ec5d15b2aa0c5c9e",
            "band_images/img_tankard_commons_2017.jpg" to "dfef9307c87b44ef9d71c1780097b98b4aabece6c3b22b2140df3307214548d9",
            "band_images/img_the_haunted_commons_2017.jpg" to "25f0ff0f0399fee4160276d268cd49ae91541daa0e2fbec543621ea29e07aa55",
            "band_images/img_turbobier_commons_2027.jpg" to "f39bc4f4d88cc77d52b87b97f141f6fa077f399d0da09eb7c83325ecc18f088e",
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

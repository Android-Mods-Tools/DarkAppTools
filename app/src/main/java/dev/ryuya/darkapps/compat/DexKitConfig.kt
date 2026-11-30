package dev.ryuya.darkapps.compat

internal object DexKitConfig {
    const val SCHEMA = 4
    const val MODULE_ID = "dev.ryuya.darkapps"
    val MODULE_VERSION
        get() = dev.ryuya.darkapps.BuildConfig.VERSION_CODE

    const val PROFILE_HASH = "5ea4587d2495b8a4ff95a1db6f0be0ffa7a19bd8d724b11b49a3365f5d662cb4"
    val FEATURE_PREFIXES = setOf<String>()
    val TARGETS = setOf("co.candyhouse.sesame2", "com.kddi.kdla.jp", "com.ugreen.aiot.connect")
    val HOSTS = TARGETS
    val CLASSES_BY_TARGET =
        mapOf(
            "co.candyhouse.sesame2" to listOf("androidx.cardview.widget.CardView"),
            "com.kddi.kdla.jp" to PovoBindings.classes,
            "com.ugreen.aiot.connect" to UgreenBindings.classes,
        )
    val KNOWN_VERSIONS =
        mapOf(
            "co.candyhouse.sesame2" to setOf(906L, 951L),
            "com.kddi.kdla.jp" to setOf(864L),
            "com.ugreen.aiot.connect" to setOf(69L),
        )
    val PROFILE_PACKAGES =
        mapOf(
            36 to TARGETS,
            37 to TARGETS,
        )
}

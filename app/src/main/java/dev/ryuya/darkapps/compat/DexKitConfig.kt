package dev.ryuya.darkapps.compat

internal object DexKitConfig {
    const val SCHEMA = 3
    const val MODULE_ID = "dev.ryuya.darkapps"
    val MODULE_VERSION
        get() = dev.ryuya.darkapps.BuildConfig.VERSION_CODE

    const val PROFILE_HASH = "5ea4587d2495b8a4ff95a1db6f0be0ffa7a19bd8d724b11b49a3365f5d662cb4"
    val FEATURE_PREFIXES = setOf<String>()
    val TARGETS = setOf("co.candyhouse.sesame2", "com.kddi.kdla.jp")
    val HOSTS = setOf("com.kddi.kdla.jp", "co.candyhouse.sesame2")
    val CLASSES_BY_TARGET =
        mapOf(
            "co.candyhouse.sesame2" to listOf("androidx.cardview.widget.CardView"),
            "com.kddi.kdla.jp" to PovoBindings.classes,
        )
    val KNOWN_VERSIONS =
        mapOf("co.candyhouse.sesame2" to setOf(906L, 951L), "com.kddi.kdla.jp" to setOf(864L))
    val PROFILE_PACKAGES =
        mapOf(
            36 to setOf("co.candyhouse.sesame2", "com.kddi.kdla.jp"),
            37 to setOf("co.candyhouse.sesame2", "com.kddi.kdla.jp"),
        )
}

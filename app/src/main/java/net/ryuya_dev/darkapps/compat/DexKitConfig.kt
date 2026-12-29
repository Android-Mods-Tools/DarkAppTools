package net.ryuya_dev.darkapps.compat

internal object DexKitConfig {
    /** キャッシュ世代スキーマ番号。構造や解決契約の変更時に更新する。 */
    const val SCHEMA = 8
    const val MODULE_ID = "net.ryuya_dev.darkapps"
    val MODULE_VERSION
        get() = net.ryuya_dev.darkapps.BuildConfig.VERSION_CODE

    val FEATURE_PREFIXES = setOf<String>()
    val TARGETS = setOf("com.kddi.kdla.jp", "com.ugreen.aiot.connect")
    val HOSTS = TARGETS
    val CLASSES_BY_TARGET =
        mapOf(
            "com.kddi.kdla.jp" to PovoBindings.classes,
            "com.ugreen.aiot.connect" to UgreenBindings.classes,
        )
    val KNOWN_VERSIONS =
        mapOf(
            "com.kddi.kdla.jp" to setOf(864L),
            "com.ugreen.aiot.connect" to setOf(69L),
        )
    const val MIN_PROFILE_SDK = 35

    /** minSdk 以降の Android で全対象パッケージを DexKit 解析可能にする。 */
    fun profilePackagesForSdk(sdk: Int): Set<String> =
        if (sdk >= MIN_PROFILE_SDK) TARGETS else emptySet()
}

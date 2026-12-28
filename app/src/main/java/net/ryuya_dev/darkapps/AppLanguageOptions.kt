package net.ryuya_dev.darkapps

import java.util.Locale

/** アプリ内言語ピッカーの選択肢と現在ロケール判定を提供する。 */
internal object AppLanguageOptions {
    /** 選択肢の BCP 47 言語タグ一覧（先頭はシステム既定）。 */
    val tags: Array<String> = arrayOf(
        "",
        "en",
        "ja",
        "ko",
        "zh-CN",
        "zh-TW",
        "ru",
        "pt-BR",
        "id",
        "tr",
        "es",
    )

    /** システム既定を除く 10 言語のネイティブ表記ラベル。 */
    private val nativeLabels: Array<String> = arrayOf(
        "English",
        "日本語",
        "한국어",
        "简体中文",
        "繁體中文",
        "Русский",
        "Português (Brasil)",
        "Bahasa Indonesia",
        "Türkçe",
        "Español",
    )

    /** ダイアログに表示する選択肢ラベル配列を生成する。 */
    fun labels(systemDefaultLabel: String): Array<String> =
        arrayOf(systemDefaultLabel, *nativeLabels)

    /** 指定インデックスに対応する言語タグを返す。 */
    fun tagAt(index: Int): String = tags.getOrElse(index) { "" }

    /**
     * 現在のアプリケーション言語タグから選択中インデックスを特定する。
     * インドネシア語（id / in）や繁体字中国語（zh-TW / zh-Hant / zh-HK 等）を適切に判定する。
     */
    fun selectedIndex(languageTag: String?): Int {
        if (languageTag.isNullOrBlank()) return 0
        val parts = languageTag.trim().replace('_', '-').lowercase(Locale.ROOT).split('-')
        val primary = parts.firstOrNull().orEmpty()
        return when (primary) {
            "en" -> 1
            "ja" -> 2
            "ko" -> 3
            "zh" -> {
                val isTraditional = parts.any { it == "hant" || it == "tw" || it == "hk" || it == "mo" }
                if (isTraditional) 5 else 4
            }
            "ru" -> 6
            "pt" -> 7
            "id", "in" -> 8
            "tr" -> 9
            "es" -> 10
            else -> 0
        }
    }
}

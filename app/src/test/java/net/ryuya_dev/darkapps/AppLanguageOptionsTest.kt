package net.ryuya_dev.darkapps

import org.junit.Assert.assertEquals
import org.junit.Test

/** アプリ内言語ピッカーの選択肢と現在ロケール判定を検証する。 */
class AppLanguageOptionsTest {
    @Test
    fun labelsAndTagsCoverSystemPlusTenLocales() {
        val labels = AppLanguageOptions.labels("System language")
        assertEquals(11, labels.size)
        assertEquals(11, AppLanguageOptions.tags.size)
        assertEquals("System language", labels[0])
        assertEquals("", AppLanguageOptions.tagAt(0))
        assertEquals("English", labels[1])
        assertEquals("en", AppLanguageOptions.tagAt(1))
        assertEquals("繁體中文", labels[5])
        assertEquals("zh-TW", AppLanguageOptions.tagAt(5))
        assertEquals("Bahasa Indonesia", labels[8])
        assertEquals("id", AppLanguageOptions.tagAt(8))
        assertEquals("Español", labels[10])
        assertEquals("es", AppLanguageOptions.tagAt(10))
    }

    @Test
    fun selectedIndexResolvesIndonesianAndChineseVariants() {
        assertEquals(0, AppLanguageOptions.selectedIndex(null))
        assertEquals(0, AppLanguageOptions.selectedIndex(""))
        assertEquals(1, AppLanguageOptions.selectedIndex("en-US"))
        assertEquals(2, AppLanguageOptions.selectedIndex("ja-JP"))
        assertEquals(3, AppLanguageOptions.selectedIndex("ko-KR"))
        assertEquals(4, AppLanguageOptions.selectedIndex("zh-CN"))
        assertEquals(4, AppLanguageOptions.selectedIndex("zh-Hans-CN"))
        assertEquals(5, AppLanguageOptions.selectedIndex("zh-TW"))
        assertEquals(5, AppLanguageOptions.selectedIndex("zh-Hant"))
        assertEquals(5, AppLanguageOptions.selectedIndex("zh-Hant-TW"))
        assertEquals(5, AppLanguageOptions.selectedIndex("zh-HK"))
        assertEquals(6, AppLanguageOptions.selectedIndex("ru-RU"))
        assertEquals(7, AppLanguageOptions.selectedIndex("pt-BR"))
        assertEquals(8, AppLanguageOptions.selectedIndex("id"))
        assertEquals(8, AppLanguageOptions.selectedIndex("id-ID"))
        assertEquals(8, AppLanguageOptions.selectedIndex("in"))
        assertEquals(8, AppLanguageOptions.selectedIndex("in_ID"))
        assertEquals(9, AppLanguageOptions.selectedIndex("tr-TR"))
        assertEquals(10, AppLanguageOptions.selectedIndex("es-419"))
    }
}

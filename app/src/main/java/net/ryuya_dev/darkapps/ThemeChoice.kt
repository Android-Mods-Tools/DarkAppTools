package net.ryuya_dev.darkapps

import kotlin.jvm.JvmStatic

/* 選択肢を追加しても既存の設定値が変わらないよう、保存値を明示する。 */
object ThemeChoice {
    const val SYSTEM: String = "system"
    const val DARK: String = "dark"
    const val LIGHT: String = "light"

    @JvmStatic
    fun valid(mode: String?): String? {
        return if (ThemeChoice.DARK == mode || ThemeChoice.LIGHT == mode) mode
        else ThemeChoice.SYSTEM
    }

    @JvmStatic
    fun dark(enabled: Boolean, mode: String?, systemDark: Boolean): Boolean {
        return enabled && (ThemeChoice.DARK == mode || (ThemeChoice.LIGHT != mode && systemDark))
    }
}

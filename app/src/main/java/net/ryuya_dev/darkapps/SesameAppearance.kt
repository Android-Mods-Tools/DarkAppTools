package net.ryuya_dev.darkapps

import android.content.res.ColorStateList
import android.content.res.Resources.NotFoundException
import android.view.View
import android.widget.TextView

/* セサミの検索ヘッダーでは、形状とスクロールを保ったまま既存の背景を着色する。 */
class SesameAppearance {
    companion object {
        // セサミ 3.0.266 の実機画面で確認した WebView の背景色。
        const val WEB_PAGE_BACKGROUND: Int = -0xdbdbd8 // 背景色 #242428
    }

    fun surface(view: View) {
        val rawId = view.getId()
        if (rawId == View.NO_ID || (rawId ushr 24) == 0 || (rawId ushr 24) == 0xff) return
        val name: String?
        try {
            name = view.getResources().getResourceEntryName(rawId)
        } catch (unnamed: NotFoundException) {
            return
        }
        if (name == "appBarLayout") {
            // AppBarLayout は XML の単色背景を Material の図形に置き換える。
            // ビューの色調整機能を使い、ホストの背景画像を維持する。
            background(view, DarkPalette.BACKGROUND)
        } else if (name == "searchEditText" && view is TextView) {
            background(view, DarkPalette.SURFACE)
            if (view.getCurrentHintTextColor() != DarkPalette.SECONDARY)
                view.setHintTextColor(DarkPalette.SECONDARY)
            val current = view.getCompoundDrawableTintList()
            if (
                current == null ||
                    current.isStateful() ||
                    current.getDefaultColor() != DarkPalette.ICON
            )
                view.setCompoundDrawableTintList(ColorStateList.valueOf(DarkPalette.ICON))
        }
    }

    private fun background(view: View, color: Int) {
        val current = view.getBackgroundTintList()
        if (current == null || current.isStateful() || current.getDefaultColor() != color)
            view.setBackgroundTintList(ColorStateList.valueOf(color))
    }
}

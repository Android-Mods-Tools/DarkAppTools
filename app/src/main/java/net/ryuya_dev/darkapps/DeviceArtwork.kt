package net.ryuya_dev.darkapps

import android.content.res.Resources
import android.content.res.Resources.NotFoundException
import android.graphics.Bitmap
import android.graphics.Bitmap.Config
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import kotlin.jvm.JvmRecord
import kotlin.jvm.Synchronized

/* povo の同梱アイコンだけを調整し、写真や QR コードは変更しない。 */
class DeviceArtwork {
    @JvmRecord
    private data class Key(val resource: Int, val width: Int, val height: Int, val density: Int) {
        override fun toString(): String =
            "Key[resource=$resource, width=$width, height=$height, density=$density]"
    }

    private val cache = object : LruCache<Key, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: Key, value: Bitmap) = value.allocationByteCount
    }

    @Synchronized
    fun map(resources: Resources, id: Int, drawable: Drawable?): Drawable? {
        if (drawable !is BitmapDrawable || (id ushr 24) == 0 || (id ushr 24) == 0xff) return drawable
        try {
            if (resources.getResourceEntryName(id) !in POVO_NAMES) return drawable
        } catch (missing: NotFoundException) {
            return drawable
        }
        val source = drawable.getBitmap()
        if (source == null || source.getWidth() * source.getHeight().toLong() > 1048576)
            return drawable
        val key = DeviceArtwork.Key(id, source.getWidth(), source.getHeight(), source.getDensity())
        var result = cache.get(key)
        if (result == null) {
            val readable: Bitmap? =
                if (source.getConfig() == Config.HARDWARE) source.copy(Config.ARGB_8888, false)
                else source
            if (readable == null) return drawable
            val pixels = IntArray(readable.getWidth() * readable.getHeight())
            readable.getPixels(
                pixels,
                0,
                readable.getWidth(),
                0,
                0,
                readable.getWidth(),
                readable.getHeight(),
            )
            for (i in pixels.indices) pixels[i] = DarkPalette.artwork(pixels[i])
            result =
                Bitmap.createBitmap(
                    pixels,
                    readable.getWidth(),
                    readable.getHeight(),
                    Config.ARGB_8888,
                )
            result.setDensity(source.getDensity())
            if (readable != source) readable.recycle()
            cache.put(key, result)
        }
        return BitmapDrawable(resources, result)
    }

    companion object {
        private val POVO_NAMES =
            setOf(
                "ic_menu_home",
                "ic_menu_shop",
                "ic_menu_faq",
                "ic_menu_help",
                "ic_menu_games",
                "ic_menu_discover",
                "ic_menu_not",
                "ic_toolbar_profile",
                "toolbar_profile_icon",
                "icon_bell",
                "ud_info_icon",
                "ic_profile_placeholder",
            )
    }
}

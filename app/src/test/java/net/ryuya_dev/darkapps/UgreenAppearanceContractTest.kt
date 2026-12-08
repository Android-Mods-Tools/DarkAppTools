package net.ryuya_dev.darkapps

import org.junit.Assert.*
import org.junit.Test

/** UgreenAppearance の契約検証・singleOrNull 厳格化を検証する単体テスト。 */
class UgreenAppearanceContractTest {
    open class FakeView
    class FakeGradientView : FakeView()
    class FakeReadableArray

    class ValidGradientManager {
        @Suppress("UNUSED_PARAMETER")
        fun setColors(view: FakeGradientView, colors: FakeReadableArray) = Unit
    }

    class AmbiguousGradientManager {
        @Suppress("UNUSED_PARAMETER")
        fun setColors(view: FakeView, colors: FakeReadableArray) = Unit

        @Suppress("UNUSED_PARAMETER")
        fun setColors(view: FakeGradientView, colors: FakeReadableArray) = Unit
    }

    class NonVoidGradientManager {
        @Suppress("UNUSED_PARAMETER")
        fun setColors(view: FakeGradientView, colors: FakeReadableArray): Int = 0
    }

    open class FakeDrawable
    class ValidCardDrawable : FakeDrawable() {
        @JvmField var e: Int = 0
        @JvmField var f: Int = 0
        @JvmField var g: Int = 0
        @JvmField var k: Boolean = false
    }

    class BrokenCardDrawable : FakeDrawable() {
        @JvmField var e: Int = 0
        @JvmField var f: Int = 0
        @JvmField var g: String = ""
        @JvmField var k: Boolean = false
    }

    class FakeComposeColorHolder {
        companion object {
            @JvmField val UNSPECIFIED: Long = 16L
            @JvmField val BLACK_SRGB: Long = 0xff000000L shl 32
            @JvmField val ZERO: Long = 0L
        }
    }

    @Test
    fun findLinearGradientSetColorsMatchesOnlyUnambiguousContract() {
        val valid =
            UgreenAppearance.findLinearGradientSetColors(
                manager = ValidGradientManager::class.java,
                readable = FakeReadableArray::class.java,
                viewBase = FakeView::class.java,
            )
        assertNotNull(valid)
        assertEquals("setColors", valid!!.name)

        // オーバーロード重複時は曖昧マッチせず null を返して安全にスキップする。
        val ambiguous =
            UgreenAppearance.findLinearGradientSetColors(
                manager = AmbiguousGradientManager::class.java,
                readable = FakeReadableArray::class.java,
                viewBase = FakeView::class.java,
            )
        assertNull(ambiguous)

        // 戻り値が void でないメソッドは除外する。
        val nonVoid =
            UgreenAppearance.findLinearGradientSetColors(
                manager = NonVoidGradientManager::class.java,
                readable = FakeReadableArray::class.java,
                viewBase = FakeView::class.java,
            )
        assertNull(nonVoid)
    }

    @Test
    fun accountCardContractAcceptsValidFieldsAndRejectsMismatches() {
        val contract =
            UgreenAppearance.resolveAccountCardContract(
                type = ValidCardDrawable::class.java,
                fillName = "e",
                startName = "f",
                endName = "g",
                shaderDirtyName = "k",
                drawableBase = FakeDrawable::class.java,
            )
        assertEquals("e", contract.fill.name)
        assertEquals("k", contract.shaderDirty.name)

        // 型不一致（g が String）の場合は NoSuchFieldException でスキップさせる。
        assertThrows(NoSuchFieldException::class.java) {
            UgreenAppearance.resolveAccountCardContract(
                type = BrokenCardDrawable::class.java,
                fillName = "e",
                startName = "f",
                endName = "g",
                shaderDirtyName = "k",
                drawableBase = FakeDrawable::class.java,
            )
        }

        // フィールド名重複は拒否する。
        assertThrows(NoSuchFieldException::class.java) {
            UgreenAppearance.resolveAccountCardContract(
                type = ValidCardDrawable::class.java,
                fillName = "e",
                startName = "e",
                endName = "g",
                shaderDirtyName = "k",
                drawableBase = FakeDrawable::class.java,
            )
        }
    }

    @Test
    fun composeColorValidatorsRejectInvalidPackageAndNonUnspecifiedValues() {
        assertThrows(ClassNotFoundException::class.java) {
            UgreenAppearance.validateComposeColorConstructor(FakeComposeColorHolder::class.java)
        }

        val validField = FakeComposeColorHolder::class.java.getField("UNSPECIFIED")
        assertEquals(
            16L,
            UgreenAppearance.resolveUnspecifiedColorValue(FakeComposeColorHolder::class.java, validField),
        )

        val srgbField = FakeComposeColorHolder::class.java.getField("BLACK_SRGB")
        assertThrows(IllegalStateException::class.java) {
            UgreenAppearance.resolveUnspecifiedColorValue(FakeComposeColorHolder::class.java, srgbField)
        }

        val zeroField = FakeComposeColorHolder::class.java.getField("ZERO")
        assertThrows(IllegalStateException::class.java) {
            UgreenAppearance.resolveUnspecifiedColorValue(FakeComposeColorHolder::class.java, zeroField)
        }
    }
}

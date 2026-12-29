package net.ryuya_dev.darkapps

import dev.ryuya.xposedkit.ProcessGuards
import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

// テストクラスから直接アクセスできないように、外観状態は別のトップレベルクラスにする。
private class PrivateSesameState private constructor(
    val dark: Boolean,
    val background: Int,
    val statusBar: Int,
    val cover: Int?,
)

class HookEntryContractTest {
    @Test
    fun onlyTheFirstPackageInTheNonIsolatedMainProcessIsEligible() {
        val packageName = "co.candyhouse.sesame2"
        fun eligible(
            processName: String? = packageName,
            isFirstPackage: Boolean = true,
            isolated: Boolean = false,
        ) = ProcessGuards.isEligibleAppProcess(
            packageName = packageName,
            processName = processName,
            isFirstPackage = isFirstPackage,
            requireMainProcess = true,
            isolated = isolated,
        )

        assertTrue(eligible())
        assertFalse(eligible(processName = "$packageName:worker"))
        assertFalse(eligible(isolated = true))
        assertFalse(eligible(isFirstPackage = false))
        assertFalse(eligible(processName = "system_server"))
    }

    @Test
    fun sesameFallbackRequiresAnExactReviewedVersion() {
        assertEquals("g8" to "d", reviewedSesameAppearanceBinding(956, "3.0.266"))
        assertEquals("m1" to "h", reviewedSesameAppearanceBinding(978, "3.0.266"))
        assertNull(reviewedSesameAppearanceBinding(951, "3.0.266"))
        assertNull(reviewedSesameAppearanceBinding(979, "3.0.266"))
        assertNull(reviewedSesameAppearanceBinding(978, "3.0.267"))
        assertNull(reviewedSesameAppearanceBinding(978, null))
    }

    @Test
    fun sesameCoverReplacesOnlyLightNeutralBackgrounds() {
        val background = SesameAppearance.WEB_PAGE_BACKGROUND
        assertEquals(background, adaptSesameCoverColor(-1))
        assertEquals(background, adaptSesameCoverColor(0xffdddddd.toInt()))
        assertEquals(background, adaptSesameCoverColor(0xffa0a0a0.toInt()))
        for (color in listOf(0xff9f9f9f.toInt(), background, 0xff3399ff.toInt(), 0x00ffffff)) {
            assertEquals(color, adaptSesameCoverColor(color))
        }
        assertNull(adaptSesameCoverColor(null))
        assertEquals(-1L, adaptSesameCoverColor(-1L))
    }

    @Test
    fun sesameDarkStateAdaptsBothLiveAndSavedCovers() {
        val contract = checkNotNull(resolveSesameStateContract(PrivateSesameState::class.java))
        val background = SesameAppearance.WEB_PAGE_BACKGROUND
        val light = contract.constructor.newInstance(false, 1, 2, -1)
        val darkWithWhiteCover = contract.constructor.newInstance(true, background, background, -1)
        for (state in listOf(
            contract.darkState(light),
            contract.darkState(darkWithWhiteCover),
            contract.darkState(savedCover = -1),
        )) {
            assertTrue(contract.darkField.getBoolean(state))
            assertEquals(background, contract.coverField.get(state))
            assertSame(state, contract.darkState(state))
        }
        assertNull(contract.coverField.get(contract.darkState(savedCover = null)))
    }

    @Test
    fun sesameStateCanBeConstructedAndReadThroughPrivateMembers() {
        val (constructor, darkField, coverField) =
            checkNotNull(resolveSesameStateContract(PrivateSesameState::class.java))
        assertTrue(Modifier.isPrivate(constructor.modifiers))
        assertTrue(Modifier.isPrivate(darkField.modifiers))
        assertTrue(Modifier.isPrivate(coverField.modifiers))

        val original = constructor.newInstance(false, 1, 2, 42)
        assertFalse(darkField.getBoolean(original))
        assertEquals(42, coverField.get(original))
        val adapted = constructor.newInstance(true, 3, 3, coverField.get(original))
        assertTrue(darkField.getBoolean(adapted))
        assertEquals(42, coverField.get(adapted))
        assertNull(coverField.get(constructor.newInstance(true, 3, 3, null)))
    }
}

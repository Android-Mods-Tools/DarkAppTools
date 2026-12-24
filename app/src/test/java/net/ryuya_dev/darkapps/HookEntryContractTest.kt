package net.ryuya_dev.darkapps

import dev.ryuya.xposedkit.ProcessGuards
import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

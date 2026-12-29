package net.ryuya_dev.darkapps

import dev.ryuya.xposedkit.ProcessGuards
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HookEntryContractTest {
    @Test
    fun onlyTheFirstPackageInTheNonIsolatedMainProcessIsEligible() {
        val packageName = "com.kddi.kdla.jp"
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
}

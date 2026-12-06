package net.ryuya_dev.darkapps.compat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** DexKitConfig の SDK 上限撤廃を検証する単体テスト。 */
class DexKitConfigSdkTest {
    @Test
    fun supportsMinSdkAndFutureAndroidVersions() {
        assertTrue(DexKitConfig.profilePackagesForSdk(34).isEmpty())
        assertEquals(DexKitConfig.TARGETS, DexKitConfig.profilePackagesForSdk(35))
        assertEquals(DexKitConfig.TARGETS, DexKitConfig.profilePackagesForSdk(37))
        assertEquals(DexKitConfig.TARGETS, DexKitConfig.profilePackagesForSdk(38))
        assertEquals(DexKitConfig.TARGETS, DexKitConfig.profilePackagesForSdk(40))
    }
}

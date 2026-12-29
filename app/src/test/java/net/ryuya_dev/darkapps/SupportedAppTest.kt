package net.ryuya_dev.darkapps

import net.ryuya_dev.darkapps.compat.DexKitConfig
import org.junit.Assert.*
import org.junit.Test

class SupportedAppTest {
    @Test
    fun unknownPackageCannotEnterTheModule() {
        assertNull(SupportedApp.find("com.android.settings"))
        assertNull(SupportedApp.find("co.candyhouse.sesame2"))
        assertEquals(SupportedApp.POVO, SupportedApp.find("com.kddi.kdla.jp"))
        assertEquals(SupportedApp.UGREEN, SupportedApp.find("com.ugreen.aiot.connect"))
    }

    @Test
    fun discoveryAndSettingsCoverTheSameTwoApps() {
        val packages = setOf("com.kddi.kdla.jp", "com.ugreen.aiot.connect")
        assertEquals(packages, SupportedApp.entries.map { it.packageName }.toSet())
        assertEquals(packages, DexKitConfig.TARGETS)
        assertEquals(packages, DexKitConfig.CLASSES_BY_TARGET.keys)
        assertEquals(packages, DexKitConfig.KNOWN_VERSIONS.keys)
        for (app in SupportedApp.entries) {
            assertEquals(setOf(app.code), DexKitConfig.KNOWN_VERSIONS.getValue(app.packageName))
        }
    }

    @Test
    fun reviewsAreIndependentForEachHost() {
        assertTrue(SupportedApp.POVO.accepts(864, "1.71.0-JP"))
        assertTrue(SupportedApp.UGREEN.accepts(69, "1.6.0.6"))
        assertFalse(SupportedApp.POVO.accepts(69, "1.6.0.6"))
        assertFalse(SupportedApp.UGREEN.accepts(864, "1.71.0-JP"))
    }

    @Test
    fun unknownUpdatesDoNotMatchReviewedVersions() {
        assertFalse(SupportedApp.POVO.accepts(864, null))
        assertFalse(SupportedApp.UGREEN.accepts(69, null))
        assertFalse(SupportedApp.UGREEN.accepts(70, "1.6.0.6"))
        assertFalse(SupportedApp.UGREEN.accepts(69, "1.6.0.7"))
        assertFalse(SupportedApp.POVO.accepts(865, "1.71.0-JP"))
        assertFalse(SupportedApp.POVO.accepts(864, "1.72.0-JP"))
    }
}

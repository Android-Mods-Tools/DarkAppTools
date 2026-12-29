package net.ryuya_dev.darkapps

import net.ryuya_dev.darkapps.compat.DexKitConfig
import org.junit.Assert.*
import org.junit.Test

class SupportedAppTest {
    @Test
    fun unknownPackageCannotEnterTheModule() {
        assertNull(SupportedApp.find("com.android.settings"))
        assertEquals(SupportedApp.POVO, SupportedApp.find("com.kddi.kdla.jp"))
        assertEquals(SupportedApp.UGREEN, SupportedApp.find("com.ugreen.aiot.connect"))
    }

    @Test
    fun reviewsAreIndependentForEachHost() {
        assertTrue(SupportedApp.SESAME.accepts(906, "3.0.266"))
        assertTrue(SupportedApp.POVO.accepts(864, "1.71.0-JP"))
        assertFalse(SupportedApp.SESAME.accepts(864, "1.71.0-JP"))
    }

    @Test
    fun reviewedSesameWebBuildUsesItsOwnAppearance() {
        assertTrue(SupportedApp.SESAME.accepts(951, "3.0.266"))
        assertTrue(SupportedApp.SESAME.usesWebAppearance(951, "3.0.266"))
        assertTrue(SupportedApp.SESAME.accepts(956, "3.0.266"))
        assertTrue(SupportedApp.SESAME.usesWebAppearance(956, "3.0.266"))
        assertTrue(SupportedApp.SESAME.accepts(978, "3.0.266"))
        assertTrue(SupportedApp.SESAME.usesWebAppearance(978, "3.0.266"))
        assertTrue(978L in DexKitConfig.KNOWN_VERSIONS.getValue(SupportedApp.SESAME.packageName))
        assertFalse(SupportedApp.SESAME.usesWebAppearance(906, "3.0.266"))
        assertFalse(SupportedApp.SESAME.accepts(952, "3.0.266"))
        assertFalse(SupportedApp.SESAME.accepts(951, "3.0.267"))
        assertFalse(SupportedApp.SESAME.accepts(978, "3.0.267"))
        assertFalse(SupportedApp.SESAME.usesWebAppearance(978, null))
        assertFalse(SupportedApp.POVO.usesWebAppearance(951, "3.0.266"))
    }

    @Test
    fun unknownUpdatesKeepTheOriginalAppearance() {
        assertTrue(SupportedApp.UGREEN.accepts(69, "1.6.0.6"))
        assertFalse(SupportedApp.UGREEN.accepts(70, "1.6.0.6"))
        assertFalse(SupportedApp.UGREEN.accepts(69, "1.6.0.7"))
        assertFalse(SupportedApp.POVO.accepts(865, "1.71.0-JP"))
        assertFalse(SupportedApp.POVO.accepts(864, "1.72.0-JP"))
    }
}

package net.ryuya_dev.darkapps.compat

import java.io.IOException
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class DiscoveryStateTest {
    @Test
    fun resetRejectsOldResultsEvenWhenTheApkIdentityIsUnchanged() {
        val state = DiscoveryState()
        val token = state.begin("same")!!
        val reset = state.reset()
        val result = GenerationStore.Result("ready")
        assertNull(state.begin("same"))
        assertFalse(state.publish(token, result))
        assertNull(state.current("same"))
        assertTrue(state.cleared(reset, true))
        val fresh = state.begin("same")!!
        assertFalse(state.publish(token, result))
        assertTrue(state.publish(fresh, result))
        assertEquals(result, state.current("same"))
        val first = state.reset()
        val last = state.reset()
        assertNull(state.current("same"))
        assertFalse(state.cleared(first, true))
        assertTrue(state.cleared(last, false))
        assertEquals("failed", state.current("same")?.state)
        assertNull(state.begin("same"))
    }

    @Test
    fun diskErrorsAreTerminalUntilTheNextReset() {
        val file = Files.createTempFile("dexkit", ".bin").toFile()
        try {
            val state = DiscoveryState()
            val token = state.begin("package")!!
            val failed = discoverSafely { GenerationStore(file).readOrExplore("package") { emptyMap() } }
            assertEquals("failed", failed.state)
            assertTrue(state.publish(token, failed))
            assertNull(state.begin("package"))
            assertFalse(state.pending)
            assertEquals("failed", discoverSafely { throw IOException() }.state)
        } finally {
            file.delete()
        }
    }

    @Test
    fun onlyUnambiguousCardColorFieldsAreAccepted() {
        val colors = listOf("p", "r", "q")
        val result = UgreenBindings.cardColors(colors, colors)
        assertEquals("p", result[UgreenBindings.CARD_FILL_FIELD])
        assertEquals("r", result[UgreenBindings.CARD_START_FIELD])
        assertEquals("q", result[UgreenBindings.CARD_END_FIELD])
        assertTrue(UgreenBindings.cardColors(colors, colors.reversed()).isEmpty())
        assertTrue(UgreenBindings.cardColors(colors + "alpha", colors + "alpha").isEmpty())
        val duplicate = listOf("x", "x", "z")
        assertTrue(UgreenBindings.cardColors(duplicate, duplicate).isEmpty())
    }
}

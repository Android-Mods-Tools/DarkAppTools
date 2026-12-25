package net.ryuya_dev.darkapps

import org.junit.Assert.*
import org.junit.Test

class CrashWindowTest {
    @Test
    fun slidingWindowRetainsTheSecondCrashAcrossTheOldBoundary() {
        var state = CrashWindow.State(emptyList())
        for (second in listOf(1L, 101L, 131L)) {
            state = CrashWindow.record(second * 1000, state)
            assertFalse(state.blocked())
            state = CrashWindow.restore(state.timestamps.joinToString(","), state.start, state.count)
        }
        state = CrashWindow.record(141_000, state)
        assertTrue(state.blocked())
        assertEquals(listOf(101_000L, 131_000L, 141_000L), state.timestamps)
        assertEquals(3, CrashWindow.record(142_000, state).count)
    }

    @Test
    fun migratesLegacyStateAndIncludesTheWindowEnd() {
        val state = CrashWindow.restore(null, 10_000, 2)
        assertTrue(CrashWindow.record(130_000, state).blocked())
        assertEquals(1, CrashWindow.record(130_001, state).count)
        assertEquals(1, CrashWindow.record(9_999, state).count)
        assertEquals(0, CrashWindow.restore(null, 1L, -1).count)
    }
}

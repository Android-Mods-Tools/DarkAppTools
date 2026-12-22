package net.ryuya_dev.darkapps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashWindowTest {
    @Test
    fun keepsCountingBlockedCrashesThroughTheInclusiveWindowEnd() {
        val start = 10_000L
        val end = start + 120_000L
        val third = checkNotNull(CrashWindow.record(end, start, 2))
        assertEquals(CrashWindow.State(start, 3), third)
        assertTrue(third.blocked())

        val fourth = checkNotNull(CrashWindow.record(end, third.start, third.count))
        assertEquals(CrashWindow.State(start, 4), fourth)
        assertTrue(fourth.blocked())
        assertEquals(CrashWindow.State(start, 5), CrashWindow.record(end, start, 4))
    }

    @Test
    fun resetsExpiredReversedAndEmptyWindows() {
        val now = 200_000L
        val first = CrashWindow.State(now, 1)
        assertEquals(first, CrashWindow.record(now, now - 120_001L, 4))
        assertEquals(first, CrashWindow.record(now, now + 1L, 4))
        assertEquals(first, CrashWindow.record(now, now - 1L, 0))
    }
}

package net.ryuya_dev.darkapps.startup

import dev.ryuya.xposedkit.CancelHandle
import dev.ryuya.xposedkit.UnlockGate
import org.junit.Assert.assertEquals
import org.junit.Test

class UnlockStartupTest {
    @Test
    fun unlockedHostInstallsImmediatelyWithoutAReceiver() {
        var calls = 0
        UnlockGate.run(
            isUnlocked = { true },
            subscribe = { error("No receiver needed") },
            onUnlocked = { calls++ },
        )
        assertEquals(1, calls)
    }

    @Test
    fun lockedHostWaitsAndDuplicateSignalsInstallOnlyOnce() {
        var unlocked = false
        var calls = 0
        var disposed = 0
        lateinit var signal: () -> Unit
        UnlockGate.run(
            isUnlocked = { unlocked },
            subscribe = { check ->
                signal = check
                CancelHandle { disposed++ }
            },
            onUnlocked = { calls++ },
        )
        signal()
        assertEquals(0, calls)
        assertEquals(0, disposed)
        unlocked = true
        signal()
        signal()
        assertEquals(1, calls)
        assertEquals(1, disposed)
    }

    @Test
    fun unlockBetweenCheckAndRegistrationDoesNotLoseStartup() {
        var unlocked = false
        var calls = 0
        var disposed = 0
        UnlockGate.run(
            isUnlocked = { unlocked },
            subscribe = {
                unlocked = true
                CancelHandle { disposed++ }
            },
            onUnlocked = { calls++ },
        )
        assertEquals(1, calls)
        assertEquals(1, disposed)
    }

    @Test
    fun synchronousSignalDuringRegistrationDisposesTheNewReceiverOnce() {
        var unlocked = false
        var calls = 0
        var disposed = 0
        UnlockGate.run(
            isUnlocked = { unlocked },
            subscribe = { check ->
                unlocked = true
                check()
                check()
                CancelHandle { disposed++ }
            },
            onUnlocked = { calls++ },
        )
        assertEquals(1, calls)
        assertEquals(1, disposed)
    }

    @Test
    fun cancellationDisposesOnceAndIgnoresLateSignals() {
        var unlocked = false
        var calls = 0
        var disposed = 0
        lateinit var signal: () -> Unit
        val handle =
            UnlockGate.run(
                isUnlocked = { unlocked },
                subscribe = { check ->
                    signal = check
                    CancelHandle { disposed++ }
                },
                onUnlocked = { calls++ },
            )
        handle.cancel()
        handle.cancel()
        assertEquals(1, disposed)
        unlocked = true
        signal()
        assertEquals(0, calls)
        assertEquals(1, disposed)
    }
}

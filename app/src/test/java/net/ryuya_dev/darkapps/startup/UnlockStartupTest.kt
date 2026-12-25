package net.ryuya_dev.darkapps.startup

import dev.ryuya.xposedkit.CancelHandle
import dev.ryuya.xposedkit.UnlockGate
import dev.ryuya.xposedkit.HotReloadGate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun retirementRetriesFailedUnlockReceiverRemoval() {
        val gate = HotReloadGate()
        var attempts = 0
        var errors = 0
        val handle = UnlockGate.run(
            isUnlocked = { false },
            subscribe = { CancelHandle { if (++attempts == 1) error("解除失敗") } },
            onError = { errors++ },
            onUnlocked = { error("取り消した初期化") },
        )
        gate.addRequiredRetireAction(handle)
        assertFalse(gate.tryRetire {})
        assertEquals(1, errors)
        assertTrue(gate.tryRetire {})
        assertEquals(2, attempts)
    }
}

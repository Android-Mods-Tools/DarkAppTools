package net.ryuya_dev.darkapps

import dev.ryuya.xposedkit.HookTransaction
import dev.ryuya.xposedkit.HotReloadGate
import io.github.libxposed.api.error.HookFailedError
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class HostSafetyTest {
    @Test
    fun failedHookOnlyRollsBackItsOwnFeatureInReverseOrder() {
        for (failure in listOf(HookFailedError("failed"), LinkageError(), AssertionError())) {
            val working = HookTransaction()
            val cleanup = mutableListOf<Int>()
            assertTrue(registerHooks(working, { throw it }) { working.addCleanup { cleanup.add(0) } })
            val partial = HookTransaction()
            val handle = Proxy.newProxyInstance(
                javaClass.classLoader, arrayOf(XposedInterface.HookHandle::class.java),
            ) { _, method, _ ->
                check(method.name == "unhook")
                cleanup.add(1)
                null
            } as XposedInterface.HookHandle
            val installed = registerHooks(partial, { assertSame(failure, it) }) {
                partial.addHook(handle)
                partial.addCleanup { cleanup.add(2) }
                throw failure
            }
            assertFalse(installed)
            assertEquals(listOf(2, 1), cleanup)
            working.releaseAll()
            assertEquals(listOf(2, 1, 0), cleanup)
        }
    }

    @Test
    fun disabledDrawingCallsOriginalExactlyOnce() {
        var calls = 0
        val result = drawingOnly(false, { ++calls }, { error("描画の停止中に実行された") })
        assertEquals(1, result)
        assertEquals(1, calls)
        assertEquals(42, drawingOnly(true, { ++calls }, { 42 }))
        assertEquals(1, calls)
    }

    @Test
    fun missingThemeIsNeverReportedAsLight() {
        assertEquals("unsupported", appearanceStatus(true, true) { false })
        assertEquals("dark", appearanceStatus(true, true) { true })
        assertEquals("light", appearanceStatus(true, false) { error("テーマ変更は不要") })
        assertEquals("disabled", appearanceStatus(false, false) { error("テーマ変更は不要") })
    }

    @Test
    fun lateResultsCannotCompleteOrCancelANewConnection() {
        var now = 0L
        val connection = HostConnection { now }
        val failed = connection.begin(8_000)
        now = 3_500
        assertTrue(connection.active(failed))
        now = 8_000
        assertFalse(connection.complete(failed))
        assertTrue(connection.cancel(failed))
        val retry = connection.begin(8_000)
        assertFalse(connection.complete(failed))
        assertFalse(connection.cancel(failed))
        assertTrue(connection.complete(retry))
        assertFalse(connection.complete(retry))
        now = 30_000
        assertTrue(connection.active(retry))
        connection.cancel()
        assertFalse(connection.active(retry))
    }

    @Test
    fun workerMustFinishBeforeTheNextGenerationCanTakeOver() {
        val gate = HotReloadGate()
        gate.track()
        val worker = BackgroundExecutors.serial("RetireTest")
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        worker.execute {
            started.countDown()
            while (release.count != 0L) {
                try {
                    release.await()
                } catch (_: InterruptedException) {
                    // 割り込みで直ちに終了しない保存処理を模擬する。
                }
            }
        }
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS))
            gate.addRequiredRetireAction { BackgroundExecutors.stop(worker, 10) }
            assertFalse(gate.tryRetire {})
            assertTrue(gate.isRetired)
            assertFalse(gate.isFullyRetired)
        } finally {
            release.countDown()
            worker.shutdownNow()
        }
        assertTrue(worker.awaitTermination(5, TimeUnit.SECONDS))
        assertTrue(gate.tryRetire { error("保存は一度だけ") })
        assertTrue(gate.isFullyRetired)
    }
}

package net.ryuya_dev.darkapps.compat

import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test

class GenerationStoreTest {
    private fun temporary(test: (File) -> Unit) {
        val dir = Files.createTempDirectory("oneui-discovery-test").toFile()
        try {
            test(dir)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun positiveAndNegativeBindingsReuseOneAttempt() = temporary { dir ->
        val store = GenerationStore(dir)
        val expected = mapOf("class" to "actual.Type", "missing" to null)
        assertEquals(expected, store.readOrExplore("v1") { expected }.bindings)
        assertEquals(expected, store.readOrExplore("v1") { error("repeated exploration") }.bindings)
        assertEquals(expected, store.readExisting("v1")!!.bindings)
    }

    @Test
    fun updatesPermitExactlyOneNewAttempt() = temporary { dir ->
        val count = AtomicInteger()
        for (version in
            listOf(
                "apk1-module1",
                "apk1-module1",
                "apk2-module1",
                "apk2-module2",
                "apk2-module2",
            )) {
            GenerationStore(dir).readOrExplore(version) {
                count.incrementAndGet()
                emptyMap()
            }
        }
        assertEquals(3, count.get())
    }

    @Test
    fun failedAndNativeUnavailableResultsAreTerminal() = temporary { dir ->
        val store = GenerationStore(dir)
        assertEquals(
            "failed",
            store.readOrExplore("failure") { throw IllegalStateException() }.state,
        )
        assertEquals("failed", store.readOrExplore("failure") { error("must not retry") }.state)
        assertEquals(
            "native-unavailable",
            store.readOrExplore("native") { throw UnsatisfiedLinkError() }.state,
        )
        assertEquals(
            "native-unavailable",
            store.readOrExplore("native") { error("must not retry") }.state,
        )
    }

    @Test
    fun interruptionRetriesUpToLimitAndRecoversOnSuccess() = temporary { dir ->
        val store = GenerationStore(dir)
        val attempts = AtomicInteger()
        repeat(2) {
            try {
                store.readOrExplore("v1") {
                    attempts.incrementAndGet()
                    throw AssertionError("simulated abrupt termination")
                }
            } catch (_: AssertionError) {}
            // 上限未満の中断は未確定扱いとして readExisting は null を返す。
            assertNull(store.readExisting("v1"))
        }
        // 3回目で成功すれば ready として回復する。
        val recovered =
            store.readOrExplore("v1") {
                attempts.incrementAndGet()
                mapOf("C:Target" to "a.b")
            }
        assertEquals("ready", recovered.state)
        assertEquals("a.b", recovered.bindings["C:Target"])
        assertEquals(3, attempts.get())
    }

    @Test
    fun interruptionClaimPreventsCrashLoopAfterMaxAttemptsAndResetsManuallyOrOnUpdate() = temporary { dir ->
        val store = GenerationStore(dir)
        repeat(GenerationStore.DEFAULT_MAX_INTERRUPTED_ATTEMPTS) {
            try {
                store.readOrExplore("v1") { throw AssertionError("simulated abrupt termination") }
            } catch (_: AssertionError) {}
        }
        // 上限到達後は再探索せず terminal な interrupted を返す。
        assertEquals("interrupted", store.readExisting("v1")?.state)
        assertEquals("interrupted", store.readOrExplore("v1") { error("must not retry") }.state)

        // バージョン更新（別世代キー）なら再探索できる。
        val updated = store.readOrExplore("v2") { mapOf("C:Target" to "v2.Type") }
        assertEquals("ready", updated.state)

        // 手動クリア後は同じ世代でも再探索できる。
        assertTrue(store.clear() > 0)
        val retried = store.readOrExplore("v1") { mapOf("C:Target" to "v1.Recovered") }
        assertEquals("ready", retried.state)
        assertEquals("v1.Recovered", retried.bindings["C:Target"])
    }

    @Test
    fun pruneExceptRemovesOnlyOlderGenerationFiles() = temporary { dir ->
        val store = GenerationStore(dir)
        store.readOrExplore("old-v1") { mapOf("k" to "1") }
        store.readOrExplore("old-v2") { mapOf("k" to "2") }
        store.readOrExplore("current-v3") { mapOf("k" to "3") }
        val staleTemp = File(dir, GenerationStore.digest("old-v1") + ".bin.tmp").apply { writeText("tmp") }
        val unrelated = File(dir, "keep-me.txt").apply { writeText("note") }

        val removed = store.pruneExcept("current-v3")
        assertEquals(3, removed)
        assertFalse(File(dir, GenerationStore.digest("old-v1") + ".bin").exists())
        assertFalse(File(dir, GenerationStore.digest("old-v2") + ".bin").exists())
        assertFalse(staleTemp.exists())
        assertTrue(File(dir, GenerationStore.digest("current-v3") + ".bin").exists())
        assertTrue(unrelated.exists())
        assertEquals("3", store.readExisting("current-v3")?.bindings?.get("k"))
    }

    @Test
    fun corruptionDoesNotCauseRepeatedExploration() = temporary { dir ->
        val store = GenerationStore(dir)
        store.readOrExplore("v1") { emptyMap() }
        File(dir, GenerationStore.digest("v1") + ".bin").writeBytes(byteArrayOf(0, 1))
        assertEquals("corrupt", store.readOrExplore("v1") { error("must not retry") }.state)
    }

    @Test
    fun concurrentInstancesShareOneExploration() = temporary { dir ->
        val count = AtomicInteger()
        val pool = Executors.newFixedThreadPool(8)
        try {
            val jobs =
                (1..32).map {
                    Callable {
                        GenerationStore(dir).readOrExplore("same") {
                            count.incrementAndGet()
                            Thread.sleep(10)
                            mapOf("result" to "one")
                        }
                    }
                }
            pool.invokeAll(jobs).forEach { assertEquals("one", it.get().bindings["result"]) }
            assertEquals(1, count.get())
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun unicodeRoundTripPreservesNullAndEmpty() {
        val expected = mapOf("日本語" to "絵文字✅", "empty" to "", "negative" to null)
        val result = GenerationStore.Result("ready", expected)
        assertEquals(result, GenerationStore.decode(GenerationStore.encode(result)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun oversizedValuesAreRejected() {
        GenerationStore.encode(GenerationStore.Result("ready", mapOf("key" to "x".repeat(4097))))
    }

    @Test
    fun resetAndPruningCannotDeleteAnActiveWrite() = temporary { dir ->
        val pool = Executors.newFixedThreadPool(4)
        val exploring = CountDownLatch(1)
        val release = CountDownLatch(1)
        val started = CountDownLatch(3)
        try {
            val writer = pool.submit<GenerationStore.Result> {
                GenerationStore(dir).readOrExplore("current") {
                    exploring.countDown()
                    check(release.await(5, TimeUnit.SECONDS))
                    mapOf("key" to "value")
                }
            }
            assertTrue(exploring.await(5, TimeUnit.SECONDS))
            val operations = listOf<() -> Any?>(
                { GenerationStore(dir).readExisting("current") },
                { GenerationStore(dir).pruneExcept("next") },
                { GenerationStore(dir).clear() },
            ).map { operation ->
                pool.submit<Any?> {
                    started.countDown()
                    operation()
                }
            }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            assertTrue(operations.none { it.isDone })
            release.countDown()
            assertEquals("ready", writer.get(5, TimeUnit.SECONDS).state)
            operations.forEach { it.get(5, TimeUnit.SECONDS) }
            assertNull(GenerationStore(dir).readExisting("current"))
        } finally {
            release.countDown()
            pool.shutdownNow()
        }
    }
}

package net.ryuya_dev.darkapps.compat

import net.ryuya_dev.darkapps.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test

/** DexKit 共通基盤の改善点（Split APK 収集・世代キー区切り・3段階ロード・待機解放）を検証するテスト。 */
class DexKitImprovementsTest {
    private fun createZip(file: File, entries: Map<String, ByteArray>) {
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            for ((name, data) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
    }

    @Test
    fun identityKeyIncludesPipeBetweenLastUpdateTimeAndApkPaths() {
        val key =
            DexKitProvider.buildIdentityKey(
                schema = 5,
                moduleVersion = 64L,
                profileHash = "hash",
                sdkInt = 36,
                fingerprint = "fp",
                packageName = "com.example.host",
                targetVersionCode = 100L,
                lastUpdateTime = 1700000000L,
                apkEntries = listOf("/data/app/base.apk:10:20", "/data/app/split.apk:30:40"),
            )
        assertEquals(
            "5|64|hash|36|fp|com.example.host|100|1700000000|/data/app/base.apk:10:20|/data/app/split.apk:30:40",
            key,
        )
    }

    @Test
    fun splitApkDexFilterAndCollectionReadsAllRootDexEntries() {
        val dir = Files.createTempDirectory("dexkit-split-test").toFile()
        try {
            val baseApk = File(dir, "base.apk")
            val featureSplit = File(dir, "split_feature.apk")
            val resourceSplit = File(dir, "split_config.xxhdpi.apk")
            createZip(
                baseApk,
                mapOf(
                    "classes.dex" to "dex-base-1".toByteArray(),
                    "classes2.dex" to "dex-base-2".toByteArray(),
                    "assets/nested.dex" to "ignored".toByteArray(),
                ),
            )
            createZip(
                featureSplit,
                mapOf(
                    "classes.dex" to "dex-split-1".toByteArray(),
                    "AndroidManifest.xml" to byteArrayOf(1, 2),
                ),
            )
            createZip(
                resourceSplit,
                mapOf(
                    "resources.arsc" to byteArrayOf(3, 4),
                    "lib/arm64-v8a/libfoo.so" to byteArrayOf(5, 6),
                ),
            )

            val dexApks = DexKitNative.filterDexApks(listOf(baseApk, featureSplit, resourceSplit))
            assertEquals(listOf(baseApk, featureSplit), dexApks)

            val collected = DexKitNative.collectDexBytes(dexApks).map { String(it) }
            assertEquals(listOf("dex-base-1", "dex-base-2", "dex-split-1"), collected)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun nativeCandidatesPreferExtractedLibThenAbiOrderedZipEntries() {
        val existingFiles = setOf("/mod/lib/arm64/libdexkit.so", "/mod/base.apk", "/mod/split_arm64.apk")
        val zipEntries =
            setOf(
                "/mod/base.apk" to "lib/armeabi-v7a/libdexkit.so",
                "/mod/split_arm64.apk" to "lib/arm64-v8a/libdexkit.so",
            )
        val candidates =
            DexKitNative.buildNativeCandidates(
                nativeLibraryDir = "/mod/lib/arm64",
                apkPaths = listOf("/mod/base.apk", "/mod/split_arm64.apk"),
                supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
                fileExists = { it in existingFiles },
                zipHasEntry = { apk, entry -> (apk to entry) in zipEntries },
            )
        assertEquals(
            listOf(
                "/mod/lib/arm64/libdexkit.so",
                "/mod/base.apk!/lib/armeabi-v7a/libdexkit.so",
                "/mod/split_arm64.apk!/lib/arm64-v8a/libdexkit.so",
            ),
            candidates,
        )
    }

    @Test
    fun abortPendingAccessClearsWaitingCallbacksToPreventLeaks() {
        DexSymbols.abortPendingAccess()
        DexSymbols.enqueueWaitingForTest {}
        DexSymbols.enqueueWaitingForTest {}
        assertEquals(2, DexSymbols.pendingCallbackCount())
        DexSymbols.abortPendingAccess()
        assertEquals(0, DexSymbols.pendingCallbackCount())
    }

    @Test
    fun detachDuringRegistrationImmediatelyUnregistersTheCompletedObserver() {
        val token = Any()
        var registered = false
        val registeredAtUnregister = mutableListOf<Boolean>()
        val unregister: () -> Unit = {
            registeredAtUnregister += registered
            registered = false
        }
        DexSymbols.attachObserverForTest(token, unregister)
        try {
            val subscribed =
                DexSymbols.registerPendingObserver(
                    token = token,
                    register = {
                        // 最初の解除が空振りした後で、サービス側の登録が完了する。
                        DexSymbols.detachObserver()
                        registered = true
                    },
                    unregister = unregister,
                )
            assertFalse(subscribed)
            assertFalse(registered)
            assertEquals(listOf(false, true), registeredAtUnregister)
        } finally {
            DexSymbols.detachObserver()
        }
    }

    @Test
    fun repeatedRegistrationAndDetachOnlyReachTheServiceOnce() {
        val token = Any()
        var registrations = 0
        var unregistrations = 0
        val register: () -> Unit = { registrations++ }
        val unregister: () -> Unit = { unregistrations++ }
        DexSymbols.attachObserverForTest(token, unregister)
        try {
            assertTrue(DexSymbols.registerPendingObserver(token, register, unregister))
            assertTrue(DexSymbols.registerPendingObserver(token, register, unregister))
            assertFalse(DexSymbols.registerPendingObserver(Any(), register, unregister))
            assertEquals(1, registrations)
            assertEquals(0, unregistrations)

            DexSymbols.detachObserver()
            DexSymbols.detachObserver()
            assertEquals(1, unregistrations)
            assertFalse(DexSymbols.registerPendingObserver(token, register, unregister))
            assertEquals(1, registrations)
        } finally {
            DexSymbols.detachObserver()
        }
    }

    @Test
    fun onlyPendingMayKeepAnObserverAfterTheSecondRead() {
        val version = BuildConfig.VERSION_CODE
        val paths = listOf("/base.apk")
        fun read(ready: Boolean, failed: Boolean = false, bytes: ByteArray? = null) =
            DexSymbols.decodeAccess("host", paths, version, ready, failed, bytes)
        assertSame(DexSymbols.Access.Pending, read(false))
        assertSame(
            DexSymbols.Access.VersionMismatch,
            DexSymbols.decodeAccess("host", paths, version - 1, false, false, null),
        )
        assertTrue(read(false, failed = true) is DexSymbols.Access.Failed)
        assertTrue(read(true, bytes = byteArrayOf(1)) is DexSymbols.Access.Failed)
        assertTrue(read(true) is DexSymbols.Access.Failed)
        val entries = mutableMapOf<String, String?>("host|C:Original" to "Actual")
        DexRuntimeCache.putList(entries, "host|paths", paths)
        val bytes = GenerationStore.encode(GenerationStore.Result("ready", entries))
        val ready = read(true, bytes = bytes) as DexSymbols.Access.Ready
        assertEquals(mapOf("C:Original" to "Actual"), ready.bindings)
        assertTrue(DexSymbols.decodeAccess("other", paths, version, true, false, bytes) is DexSymbols.Access.Failed)
    }
}

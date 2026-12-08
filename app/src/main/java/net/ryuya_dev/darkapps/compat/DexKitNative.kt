package net.ryuya_dev.darkapps.compat

import android.content.Context
import android.os.Build
import java.io.File
import java.util.zip.ZipFile
import org.luckypray.dexkit.DexKitBridge

/**
 * DexKit ネイティブライブラリの3段階ロードと、Split APK を含むブリッジ生成を担うヘルパー。
 */
internal object DexKitNative {
    private const val LIBRARY_NAME = "dexkit"
    private const val SHARED_OBJECT_NAME = "libdexkit.so"

    @Volatile private var loaded = false

    /**
     * DexKit ネイティブライブラリを3段階でロードする。
     * 1. 通常の System.loadLibrary
     * 2. モジュールの nativeLibraryDir 配下の libdexkit.so
     * 3. モジュール APK 内の lib/<abi>/libdexkit.so (extractNativeLibs=false 対応)
     */
    fun load(context: Context? = null) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            try {
                System.loadLibrary(LIBRARY_NAME)
                loaded = true
                return
            } catch (_: UnsatisfiedLinkError) {
                // ホストプロセス内など標準パスで見つからない場合はモジュール側から解決する。
            }
            val moduleInfo = resolveModuleInfo(context)
            val nativeLibDir = moduleInfo?.nativeLibraryDir
            val apkPaths =
                moduleInfo?.let { info ->
                    buildList {
                        info.sourceDir?.let(::add)
                        info.splitSourceDirs?.forEach(::add)
                    }
                }.orEmpty()
            val candidates =
                buildNativeCandidates(
                    nativeLibraryDir = nativeLibDir,
                    apkPaths = apkPaths,
                    supportedAbis = Build.SUPPORTED_ABIS.toList(),
                    fileExists = { File(it).isFile },
                    zipHasEntry = ::zipContainsEntry,
                )
            var lastError: Throwable? = null
            for (path in candidates) {
                try {
                    System.load(path)
                    loaded = true
                    return
                } catch (error: LinkageError) {
                    lastError = error
                }
            }
            throw UnsatisfiedLinkError(
                "libdexkit.so のロードに失敗しました (候補数=${candidates.size})",
            ).apply {
                if (lastError != null) initCause(lastError)
            }
        }
    }

    /**
     * base APK およびすべての split APK を対象に DexKitBridge を開いて処理を実行する。
     * DEX を含む APK が複数ある場合は全 DEX バイト列を統合して単一ブリッジを生成する。
     */
    fun <T> withBridge(
        apks: List<File>,
        context: Context? = null,
        block: (DexKitBridge) -> T,
    ): T {
        require(apks.isNotEmpty()) { "探索対象の APK が指定されていません" }
        load(context)
        val dexApks = filterDexApks(apks)
        val bridge =
            if (dexApks.size > 1) {
                val dexBytes = collectDexBytes(dexApks)
                check(dexBytes.isNotEmpty()) { "Split APK 群から DEX を読み込めませんでした" }
                DexKitBridge.create(dexBytes)
            } else {
                val target = dexApks.singleOrNull() ?: apks.first()
                DexKitBridge.create(target.path)
            }
        return bridge.use { opened ->
            opened.setThreadNum(2)
            block(opened)
        }
    }

    /** ルート直下に DEX エントリを1つ以上含む APK ファイルのみを抽出する。 */
    internal fun filterDexApks(apks: List<File>): List<File> =
        apks.filter { file ->
            file.isFile &&
                runCatching {
                    ZipFile(file).use { zip ->
                        zip.entries().asSequence().any { isRootDexEntry(it.name, it.isDirectory) }
                    }
                }.getOrDefault(false)
        }

    /** 複数 APK からルート直下の全 DEX エントリを安定した順序で読み込む。 */
    internal fun collectDexBytes(apks: List<File>): Array<ByteArray> {
        val entries = mutableListOf<ByteArray>()
        for (apk in apks) {
            ZipFile(apk).use { zip ->
                val dexEntries =
                    zip.entries()
                        .asSequence()
                        .filter { isRootDexEntry(it.name, it.isDirectory) }
                        .sortedBy { it.name }
                        .toList()
                for (entry in dexEntries) {
                    zip.getInputStream(entry).use { stream ->
                        entries += stream.readBytes()
                    }
                }
            }
        }
        return entries.toTypedArray()
    }

    /** APK ルート直下の DEX ファイルエントリかどうかを判定する。 */
    internal fun isRootDexEntry(entryName: String, isDirectory: Boolean): Boolean =
        !isDirectory && !entryName.contains('/') && entryName.endsWith(".dex")

    /** ネイティブライブラリのフォールバック探索候補パス一覧を組み立てる。 */
    internal fun buildNativeCandidates(
        nativeLibraryDir: String?,
        apkPaths: List<String>,
        supportedAbis: List<String>,
        fileExists: (String) -> Boolean,
        zipHasEntry: (String, String) -> Boolean,
    ): List<String> = buildList {
        if (!nativeLibraryDir.isNullOrEmpty()) {
            val extracted = File(nativeLibraryDir, SHARED_OBJECT_NAME).path
            if (fileExists(extracted)) add(extracted)
        }
        for (apkPath in apkPaths) {
            if (!fileExists(apkPath)) continue
            for (abi in supportedAbis) {
                val entryPath = "lib/$abi/$SHARED_OBJECT_NAME"
                if (zipHasEntry(apkPath, entryPath)) {
                    add("$apkPath!/$entryPath")
                }
            }
        }
    }

    private fun resolveModuleInfo(context: Context?): android.content.pm.ApplicationInfo? {
        if (context == null) return null
        if (context.packageName == DexKitConfig.MODULE_ID) return context.applicationInfo
        return runCatching {
            context.packageManager.getApplicationInfo(DexKitConfig.MODULE_ID, 0)
        }.getOrNull()
    }

    private fun zipContainsEntry(apkPath: String, entryPath: String): Boolean =
        runCatching {
            ZipFile(apkPath).use { zip -> zip.getEntry(entryPath) != null }
        }.getOrDefault(false)
}

package net.ryuya_dev.darkapps.compat

import android.content.*
import android.database.Cursor
import android.net.Uri
import android.os.*
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import net.ryuya_dev.darkapps.BackgroundExecutors
import net.ryuya_dev.darkapps.BuildConfig
import net.ryuya_dev.darkapps.SupportedApp
import org.json.JSONObject

/**
 * モジュール固定の対象アプリに対して DexKit 解析とキャッシュ提供を行う ContentProvider。
 * 外部呼び出し元から任意の APK パスやクエリを渡すことはできない。
 */
class DexKitProvider : ContentProvider() {
    private val worker = BackgroundExecutors.serial("DexKitFirstStartup")
    private val results = ConcurrentHashMap<String, Pair<String, GenerationStore.Result>>()
    private val pending = ConcurrentHashMap.newKeySet<String>()
    private val discoveryStarts = java.util.concurrent.atomic.AtomicInteger()

    override fun onCreate(): Boolean {
        // メインスレッドでの同期ディスク I/O や PackageManager IPC を避けるためバックグラウンドで初期化する。
        worker.execute { refresh() }
        return true
    }

    private fun catalog(): JSONObject =
        DexKitProvider::class
            .java
            .classLoader!!
            .getResourceAsStream("oneui-dexkit-profiles.json")!!
            .bufferedReader()
            .use { JSONObject(it.readText()) }

    private fun identity(pkg: String): Pair<String, List<File>>? =
        try {
            val c = context!!
            val info = c.packageManager.getApplicationInfo(pkg, 0)
            val version = c.packageManager.getPackageInfo(pkg, 0)
            val paths = (listOf(info.sourceDir) + info.splitSourceDirs.orEmpty()).map(::File)
            val moduleVersion = c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode
            val apkEntries = paths.map { "${it.path}:${it.length()}:${it.lastModified()}" }
            val key =
                buildIdentityKey(
                    schema = DexKitConfig.SCHEMA,
                    moduleVersion = moduleVersion,
                    profileHash = DexKitConfig.PROFILE_HASH,
                    sdkInt = Build.VERSION.SDK_INT,
                    fingerprint = Build.FINGERPRINT,
                    packageName = pkg,
                    targetVersionCode = version.longVersionCode,
                    lastUpdateTime = version.lastUpdateTime,
                    apkEntries = apkEntries,
                )
            key to paths
        } catch (_: Exception) {
            null
        }

    private fun refresh() {
        for (pkg in DexKitConfig.TARGETS) {
            if (pkg !in DexKitConfig.profilePackagesForSdk(Build.VERSION.SDK_INT)) continue
            val (generation, files) = identity(pkg) ?: continue
            if (results[pkg]?.first == generation || generation in pending) continue
            val store = GenerationStore(File(context!!.filesDir, "dexkit-bindings/$pkg"))
            val cached = store.readExisting(generation)
            if (cached != null) {
                results[pkg] = generation to cached
                store.pruneExcept(generation)
                continue
            }
            if (!pending.add(generation)) continue
            worker.execute {
                try {
                    val result =
                        store.readOrExplore(generation) {
                            discoveryStarts.incrementAndGet()
                            when (SupportedApp.find(pkg)) {
                                SupportedApp.POVO -> return@readOrExplore PovoBindings.explore(files)
                                SupportedApp.UGREEN -> return@readOrExplore UgreenBindings.explore(files)
                                SupportedApp.SESAME -> Unit
                                null -> error("Missing supported host")
                            }
                            SesameBindings.exploreWeb(files)?.let { return@readOrExplore it }
                            val profiles = catalog().getJSONArray("profiles")
                            val matchingProfiles = mutableListOf<JSONObject>()
                            var bestFallbackSdk = -1
                            val fallbackProfiles = mutableListOf<JSONObject>()
                            for (i in 0 until profiles.length()) {
                                val profile = profiles.getJSONObject(i)
                                if (profile.getString("package") != pkg) continue
                                val profileSdk = profile.getInt("sdk")
                                if (profileSdk == Build.VERSION.SDK_INT) {
                                    matchingProfiles.add(profile)
                                } else if (profileSdk <= Build.VERSION.SDK_INT) {
                                    if (profileSdk > bestFallbackSdk) {
                                        bestFallbackSdk = profileSdk
                                        fallbackProfiles.clear()
                                        fallbackProfiles.add(profile)
                                    } else if (profileSdk == bestFallbackSdk) {
                                        fallbackProfiles.add(profile)
                                    }
                                }
                            }
                            val selectedProfiles =
                                if (matchingProfiles.isNotEmpty()) matchingProfiles else fallbackProfiles
                            val output = linkedMapOf<String, String?>()
                            var matchedProfile = false
                            for (profile in selectedProfiles) {
                                // 既知プロファイルを基に全 APK (base + splits) を探索する。未対応 SDK の場合は最新の既知プロファイルへフォールバックする。
                                val resolved = DexKitEngine.explore(files, profile)
                                for ((key, value) in resolved) {
                                    if (!output.containsKey(key)) output[key] = value
                                    else if (output[key] != value) output[key] = null
                                }
                                matchedProfile = true
                            }
                            check(matchedProfile) { "No reviewed Android profile" }
                            output
                        }
                    store.pruneExcept(generation)
                    results[pkg] = generation to result
                    context!!
                        .contentResolver
                        .notifyChange(
                            Uri.parse("content://${context!!.packageName}.dexkit/ready"),
                            null,
                        )
                } finally {
                    pending.remove(generation)
                }
            }
        }
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val uid = Binder.getCallingUid()
        val own = uid == context!!.applicationInfo.uid
        if (method == "status") {
            require(own || uid == 2000 || uid == 0) { "Status caller unavailable" }
            refresh()
            return Bundle().apply {
                putString("state", if (pending.isEmpty()) "idle" else "preparing")
                putInt("completed", results.size)
                putInt("discoveryStarts", discoveryStarts.get())
                for ((pkg, value) in results) {
                    putString(pkg, value.second.state)
                    putInt("$pkg.unresolved", value.second.bindings.values.count { it == null })
                }
            }
        }
        if (method == "reset") {
            // 手動リセット時はモジュール自身のみがキャッシュ消去と再探索を起動できる。
            require(own) { "Reset caller unavailable" }
            val targets =
                if (arg != null && arg in DexKitConfig.TARGETS) setOf(arg) else DexKitConfig.TARGETS
            worker.execute {
                for (pkg in targets) {
                    results.remove(pkg)
                    GenerationStore(File(context!!.filesDir, "dexkit-bindings/$pkg")).clear()
                }
                refresh()
            }
            return Bundle().apply { putBoolean("reset", true) }
        }
        require(
            method in setOf("bindings", "feature_begin", "feature_finish") &&
                arg != null &&
                (own || arg in DexKitConfig.HOSTS),
        ) {
            "Unsupported request"
        }
        require(own || context!!.packageManager.getPackagesForUid(uid).orEmpty().contains(arg)) {
            "Host UID mismatch"
        }
        if (method.startsWith("feature_")) return feature(method, checkNotNull(extras))
        refresh()
        val merged = linkedMapOf<String, String?>()
        val targets = if (own) DexKitConfig.TARGETS else setOf(checkNotNull(arg))
        var ready = true
        for (pkg in targets) {
            if (pkg !in DexKitConfig.profilePackagesForSdk(Build.VERSION.SDK_INT)) continue
            val expected = identity(pkg) ?: continue
            val result = results[pkg]
            if (result == null || result.first != expected.first) {
                ready = false
                continue
            }
            val data =
                if (result.second.state == "ready") result.second.bindings
                else DexKitConfig.CLASSES_BY_TARGET[pkg].orEmpty().associate { "C:$it" to null }
            DexRuntimeCache.putList(merged, "$pkg|paths", expected.second.map { it.path })
            for ((key, value) in data) merged["$pkg|$key"] = value
        }
        return Bundle().apply {
            putInt("moduleVersion", BuildConfig.VERSION_CODE)
            putBoolean("ready", ready)
            if (ready) {
                val bytes = GenerationStore.encode(GenerationStore.Result("ready", merged))
                check(bytes.size <= 512 * 1024) { "Binding bundle too large" }
                putByteArray("snapshot", bytes)
            }
        }
    }

    /** 固定された機能ファミリーおよびインストール済み対象 APK パスのみキャッシュエントリを所有できる。 */
    private fun feature(method: String, request: Bundle): Bundle {
        val rule = checkNotNull(request.getString("rule"))
        require(rule.length <= 4096 && DexKitConfig.FEATURE_PREFIXES.any { rule.startsWith(it) }) {
            "Unrecognized feature rule"
        }
        val apk = checkNotNull(request.getString("apk"))
        val sources =
            DexKitConfig.TARGETS.mapNotNull { pkg ->
                identity(pkg)?.let { Triple(pkg, it.first, it.second) }
            }
        val source =
            sources.singleOrNull { (_, _, files) -> files.any { it.path == apk } }
                ?: throw SecurityException("Feature APK is not an installed target")
        val store = GenerationStore(File(context!!.filesDir, "dexkit-features/${source.first}"))
        val generation = source.second + "|feature=" + rule
        return Bundle().apply {
            if (method == "feature_begin") {
                val claim = store.beginExternal(generation)
                claim.token?.let { putString("token", it) }
                val bytes = GenerationStore.encode(claim.result)
                check(bytes.size <= 512 * 1024)
                putByteArray("snapshot", bytes)
            } else {
                val bytes = checkNotNull(request.getByteArray("snapshot"))
                require(bytes.size <= 512 * 1024)
                putBoolean(
                    "saved",
                    store.finishExternal(
                        generation,
                        checkNotNull(request.getString("token")),
                        GenerationStore.decode(bytes),
                    ),
                )
            }
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException()

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int =
        throw UnsupportedOperationException()

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<String>?,
    ): Int = throw UnsupportedOperationException()

    companion object {
        /** 世代識別キーを '|' 区切りで一貫して構築する。 */
        internal fun buildIdentityKey(
            schema: Int,
            moduleVersion: Long,
            profileHash: String,
            sdkInt: Int,
            fingerprint: String,
            packageName: String,
            targetVersionCode: Long,
            lastUpdateTime: Long,
            apkEntries: List<String>,
        ): String =
            buildList {
                    add(schema.toString())
                    add(moduleVersion.toString())
                    add(profileHash)
                    add(sdkInt.toString())
                    add(fingerprint)
                    add(packageName)
                    add(targetVersionCode.toString())
                    add(lastUpdateTime.toString())
                    addAll(apkEntries)
                }
                .joinToString("|")
    }
}

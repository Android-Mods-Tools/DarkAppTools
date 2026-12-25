package net.ryuya_dev.darkapps.compat

import android.content.*
import android.database.Cursor
import android.net.Uri
import android.os.*
import java.io.File
import net.ryuya_dev.darkapps.ConfigurationAccess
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
    private val states = DexKitConfig.TARGETS.associateWith { DiscoveryState() }
    private val discoveryStarts = java.util.concurrent.atomic.AtomicInteger()

    override fun onCreate(): Boolean = true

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
            val version = c.packageManager.getPackageInfo(pkg, 0)
            val info = checkNotNull(version.applicationInfo)
            val paths = (listOf(info.sourceDir) + info.splitSourceDirs.orEmpty()).map(::File)
            val moduleVersion = BuildConfig.VERSION_CODE.toLong()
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

    private fun refresh(targets: Set<String>): Map<String, Pair<String, List<File>>> {
        val identities = mutableMapOf<String, Pair<String, List<File>>>()
        for (pkg in targets) {
            if (pkg !in DexKitConfig.profilePackagesForSdk(Build.VERSION.SDK_INT)) continue
            val current = identity(pkg) ?: continue
            identities[pkg] = current
            val (key, files) = current
            val state = states.getValue(pkg)
            val token = synchronized(states) { state.begin(key) } ?: continue
            worker.execute {
                if (!synchronized(states) { state.isCurrent(token) }) return@execute
                val result = discoverSafely {
                    val store = store(pkg)
                    val value = store.readOrExplore(key) {
                        discoveryStarts.incrementAndGet()
                        when (SupportedApp.find(pkg)) {
                            SupportedApp.POVO -> PovoBindings.explore(files)
                            SupportedApp.UGREEN -> UgreenBindings.explore(files)
                            SupportedApp.SESAME -> exploreSesame(pkg, files)
                            null -> error("Missing supported host")
                        }
                    }
                    store.pruneExcept(key)
                    value
                }
                if (synchronized(states) { state.publish(token, result) }) notifyReady()
            }
        }
        return identities
    }

    private fun store(pkg: String) = GenerationStore(File(context!!.filesDir, "dexkit-bindings/$pkg"))

    private fun notifyReady() {
        try {
            context!!.contentResolver.notifyChange(ConfigurationAccess.dexkitUri, null, 0)
        } catch (_: RuntimeException) {
            // 通知できない場合も確定した結果は次の問い合わせで取得できる。
        }
    }

    private fun reset(targets: Set<String>) {
        val requests = synchronized(states) {
            targets.associateWith { states.getValue(it).reset() }
        }
        worker.execute {
            for ((pkg, token) in requests) {
                val result = discoverSafely {
                    store(pkg).clear()
                    GenerationStore.Result("ready")
                }
                val success = result.state == "ready"
                if (!synchronized(states) { states.getValue(pkg).cleared(token, success) }) continue
                if (success) refresh(setOf(pkg))
                notifyReady()
            }
        }
    }

    private fun exploreSesame(pkg: String, files: List<File>): Map<String, String?> =
        DexKitNative.withBridge(files) { bridge ->
            SesameBindings.exploreWeb(bridge)?.let { return@withBridge it }
            val profiles = catalog().getJSONArray("profiles")
            val candidates = (0 until profiles.length()).map(profiles::getJSONObject)
                .filter { it.getString("package") == pkg && it.getInt("sdk") <= Build.VERSION.SDK_INT }
            val sdk = candidates.maxOf { it.getInt("sdk") }
            val output = linkedMapOf<String, String?>()
            for (profile in candidates.filter { it.getInt("sdk") == sdk }) {
                for ((key, value) in DexKitEngine.explore(bridge, files, profile)) {
                    if (!output.containsKey(key)) output[key] = value
                    else if (output[key] != value) output[key] = null
                }
            }
            output
        }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val uid = Binder.getCallingUid()
        val own = uid == context!!.applicationInfo.uid
        if (method == "status") {
            require(own || uid == 2000 || uid == 0) { "Status caller unavailable" }
            val targets = refresh(DexKitConfig.TARGETS)
            return synchronized(states) {
                val results = targets.mapNotNull { (pkg, value) ->
                    states.getValue(pkg).current(value.first)?.let { pkg to it }
                }
                Bundle().apply {
                    putString("state", when {
                        states.values.any { it.resetting } -> "resetting"
                        states.values.any { it.pending } -> "preparing"
                        else -> "idle"
                    })
                    putInt("completed", results.size)
                    putInt("discoveryStarts", discoveryStarts.get())
                    for ((pkg, value) in results) {
                        putString(pkg, value.state)
                        putInt("$pkg.unresolved", value.bindings.values.count { it == null })
                    }
                }
            }
        }
        if (method == "reset") {
            // 手動リセット時はモジュール自身のみがキャッシュ消去と再探索を起動できる。
            require(own) { "Reset caller unavailable" }
            val targets =
                if (arg != null && arg in DexKitConfig.TARGETS) setOf(arg) else DexKitConfig.TARGETS
            reset(targets)
            return Bundle().apply {
                putBoolean("reset", true)
                putString("state", "accepted")
            }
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
        val targets = if (own) DexKitConfig.TARGETS else setOf(checkNotNull(arg))
        if (method.startsWith("feature_")) return feature(method, checkNotNull(extras), targets)
        val identities = refresh(targets)
        return synchronized(states) {
            val merged = linkedMapOf<String, String?>()
            var failed = !own && identities.isEmpty()
            var pending = false
            for ((pkg, expected) in identities) {
                val value = states.getValue(pkg).current(expected.first)
                when {
                    value == null -> pending = true
                    value.state != "ready" -> failed = true
                    else -> {
                        DexRuntimeCache.putList(merged, "$pkg|paths", expected.second.map { it.path })
                        for ((key, binding) in value.bindings) merged["$pkg|$key"] = binding
                    }
                }
            }
            Bundle().apply {
                putInt("moduleVersion", BuildConfig.VERSION_CODE)
                putBoolean("failed", failed)
                putBoolean("ready", !failed && !pending)
                if (!failed && !pending) {
                    val bytes = GenerationStore.encode(GenerationStore.Result("ready", merged))
                    check(bytes.size <= 512 * 1024) { "Binding bundle too large" }
                    putByteArray("snapshot", bytes)
                }
            }
        }
    }

    /** 固定された機能ファミリーおよびインストール済み対象 APK パスのみキャッシュエントリを所有できる。 */
    private fun feature(method: String, request: Bundle, targets: Set<String>): Bundle {
        val rule = checkNotNull(request.getString("rule"))
        require(rule.length <= 4096 && DexKitConfig.FEATURE_PREFIXES.any { rule.startsWith(it) }) {
            "Unrecognized feature rule"
        }
        val apk = checkNotNull(request.getString("apk"))
        val sources =
            targets.mapNotNull { pkg ->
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

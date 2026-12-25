package net.ryuya_dev.darkapps.compat

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import java.io.File
import java.lang.reflect.Field
import java.lang.reflect.Member
import java.lang.reflect.Method
import java.util.WeakHashMap
import net.ryuya_dev.darkapps.BackgroundExecutors
import net.ryuya_dev.darkapps.BuildConfig
import net.ryuya_dev.darkapps.ConfigurationAccess
import net.ryuya_dev.darkapps.protectHost

/** 反射には APK ごとの検証結果を使い、フック内での探索や通信を避ける。 */
object DexSymbols {
    private data class Group(
        val paths: List<String>,
        val bindings: Map<String, String?>,
        val ambiguous: Boolean = false,
    ) {
        val classes =
            bindings.entries
                .filter { it.key.startsWith("C:") && it.value != null }
                .associate { it.value!! to it.key.removePrefix("C:") }
        val invocations =
            bindings.entries
                .filter { it.key.startsWith("M:") }
                .groupBy { entry ->
                    val key = entry.key
                    val params = key.substringAfter('(').removeSuffix(")")
                    key.substringBefore('(') +
                        "#" +
                        if (params.isEmpty()) 0 else params.count { it == ',' } + 1
                }
                .mapValues { (_, entries) -> entries.map { it.value }.distinct() }
        val members =
            buildMap<String, String> {
                for ((key, value) in bindings) {
                    if (value == null || (!key.startsWith("M:") && !key.startsWith("F:"))) continue
                    val owner = key.substring(2).substringBefore('#')
                    val actualOwner = bindings["C:$owner"] ?: owner
                    val legacy = key.substringAfter('#').substringBefore('(')
                    val suffix = if (key.startsWith("M:")) "(" + key.substringAfter('(') else ""
                    val actualKey = key.take(2) + actualOwner + "#" + value + suffix
                    val old = get(actualKey)
                    put(actualKey, if (old != null && old != legacy) "!ambiguous" else legacy)
                }
            }
    }

    private data class Snapshot(val epoch: Long, val groups: List<Group>)

    private class ObserverBinding(val token: Any, val unregister: () -> Unit)

    @Volatile private var snapshot = Snapshot(0, emptyList())
    @Volatile private var configured = false
    @Volatile private var prepared = false
    @Volatile private var reviewedHost = false
    private class Waiter(val ready: () -> Unit, val failed: () -> Unit)

    internal sealed interface Access {
        class Ready(val paths: List<String>, val bindings: Map<String, String?>) : Access
        object Pending : Access
        object VersionMismatch : Access
        class Failed(val retryAccess: Boolean = false) : Access
    }

    private val waiting = mutableListOf<Waiter>()
    private var pendingObserver: ObserverBinding? = null
    private var observerRegistered = false
    private val binderExecutor = BackgroundExecutors.serial("DexSymbolsBinder", daemon = true)
    private val main by lazy { Handler(Looper.getMainLooper()) }
    @Volatile private var retired = false
    private val failedUnregister = mutableSetOf<() -> Unit>()

    private fun attachObserver(token: Any, unregister: () -> Unit) {
        synchronized(waiting) {
            pendingObserver = ObserverBinding(token, unregister)
            observerRegistered = false
        }
    }

    private fun release(unregister: () -> Unit) {
        val success = try {
            unregister()
            true
        } catch (_: IllegalArgumentException) {
            true
        } catch (failure: Throwable) {
            if (failure is VirtualMachineError) throw failure
            false
        }
        synchronized(failedUnregister) {
            if (success) failedUnregister.remove(unregister) else failedUnregister.add(unregister)
        }
    }

    /** 監視を無効にしてから、ロックの外で登録を解除する。 */
    private fun detachLocked(): ObserverBinding? {
        val current = pendingObserver
        pendingObserver = null
        observerRegistered = false
        return current
    }

    fun detachObserver() {
        val binding = synchronized(waiting) { detachLocked() } ?: return
        release(binding.unregister)
    }

    /** 登録中に解除された場合は、登録完了直後にも同じ監視対象を解除する。 */
    internal fun registerPendingObserver(
        token: Any,
        register: () -> Unit,
        unregister: () -> Unit,
    ): Boolean {
        synchronized(waiting) {
            if (pendingObserver?.token !== token) return false
            if (observerRegistered) return true
        }
        try {
            register()
        } catch (failure: Throwable) {
            if (failure is VirtualMachineError) throw failure
            return false
        }
        synchronized(waiting) {
            if (pendingObserver?.token === token) {
                observerRegistered = true
                return true
            }
        }
        release(unregister)
        return false
    }

    internal fun abortPendingAccess() {
        val binding = synchronized(waiting) {
            waiting.clear()
            configured = false
            prepared = false
            reviewedHost = false
            snapshot = Snapshot(snapshot.epoch + 1, emptyList())
            detachLocked()
        }
        if (binding != null) {
            if (binding.token is ContentObserver) main.removeCallbacksAndMessages(binding.token)
            release(binding.unregister)
        }
    }

    internal fun retire(): Boolean {
        retired = true
        abortPendingAccess()
        main.removeCallbacksAndMessages(null)
        val stopped = BackgroundExecutors.stop(binderExecutor)
        synchronized(failedUnregister) { failedUnregister.toList() }.forEach(::release)
        return stopped && synchronized(failedUnregister) { failedUnregister.isEmpty() }
    }

    internal fun pendingCallbackCount(): Int = synchronized(waiting) { waiting.size }

    internal fun enqueueWaitingForTest(action: () -> Unit) {
        synchronized(waiting) { waiting += Waiter(action) {} }
    }

    internal fun attachObserverForTest(token: Any, unregister: () -> Unit) {
        attachObserver(token, unregister)
    }

    /** 既知版は従来どおり起動し、未知版と再接続時には検証結果の到着まで待つ。 */
    internal fun whenPrepared(
        context: Context,
        info: android.content.pm.PackageInfo,
        requireProof: Boolean,
        onFailure: () -> Unit,
        action: () -> Unit,
    ) {
        val pkg = context.packageName
        if (retired || pkg !in DexKitConfig.HOSTS) return
        val start: Boolean
        val immediate: Boolean
        synchronized(waiting) {
            start = !configured
            if (start) {
                val app = info.applicationInfo ?: context.applicationInfo
                reviewedHost = info.longVersionCode in DexKitConfig.KNOWN_VERSIONS[pkg].orEmpty()
                val bindings = if (reviewedHost) emptyMap()
                    else DexKitConfig.CLASSES_BY_TARGET[pkg].orEmpty().associate { "C:$it" to null }
                val paths = listOf(app.sourceDir) + app.splitSourceDirs.orEmpty()
                snapshot = Snapshot(snapshot.epoch + 1, listOf(Group(paths, bindings)))
                configured = true
            }
            immediate = prepared || (!requireProof && reviewedHost)
            if (!immediate) waiting += Waiter(action, onFailure)
        }
        if (start) awaitAccess(context.applicationContext ?: context)
        if (immediate) protectHost(action)
    }

    private fun read(context: Context): Access {
        val result = try {
            val client = context.contentResolver.acquireUnstableContentProviderClient(ConfigurationAccess.dexkitUri)
                ?: return Access.Failed(retryAccess = true)
            client.use { it.call("bindings", context.packageName, null) }
                ?: return Access.Failed(retryAccess = true)
        } catch (_: Exception) {
            return Access.Failed(retryAccess = true)
        }
        return decodeAccess(
            context.packageName, snapshot.groups.singleOrNull()?.paths.orEmpty(),
            result.getInt("moduleVersion"), result.getBoolean("ready"), result.getBoolean("failed"),
            result.getByteArray("snapshot"),
        )
    }

    internal fun decodeAccess(
        packageName: String, expectedPaths: List<String>, version: Int,
        ready: Boolean, failed: Boolean, bytes: ByteArray?,
    ): Access {
        if (version != BuildConfig.VERSION_CODE) return Access.VersionMismatch
        if (failed) return Access.Failed()
        if (!ready) return Access.Pending
        if (bytes == null) return Access.Failed()
        return try {
            val decoded = GenerationStore.decode(bytes)
            if (decoded.state != "ready") return Access.Failed()
            val prefix = "$packageName|"
            val values = decoded.bindings.filterKeys { it.startsWith(prefix) }.mapKeys { it.key.removePrefix(prefix) }
            if (expectedPaths.isEmpty() || values["paths.count"]?.toIntOrNull() != expectedPaths.size ||
                expectedPaths.indices.any { values["paths.$it"] != expectedPaths[it] }
            ) return Access.Failed()
            Access.Ready(expectedPaths, values.filterKeys {
                it.startsWith("C:") || it.startsWith("M:") || it.startsWith("F:")
            })
        } catch (_: Exception) {
            Access.Failed()
        }
    }

    private fun awaitAccess(context: Context) {
        DexRuntimeCache.configure(context)
        val uri = ConfigurationAccess.dexkitUri
        val deadline = android.os.SystemClock.uptimeMillis() + 15_000L
        lateinit var observer: ContentObserver
        fun active() = synchronized(waiting) { !retired && pendingObserver?.token === observer }

        fun finish(result: Access) {
            if (result == Access.Pending) return
            synchronized(waiting) {
                if (!active()) return
                main.postAtTime({
                    protectHost {
                        val success = result is Access.Ready && android.os.SystemClock.uptimeMillis() < deadline
                        val binding: ObserverBinding
                        val actions = synchronized(waiting) {
                            if (!active()) return@protectHost
                            binding = checkNotNull(detachLocked())
                            main.removeCallbacksAndMessages(observer)
                            prepared = success
                            configured = success
                            if (success && result is Access.Ready) {
                                val group = Group(result.paths, result.bindings)
                                snapshot = Snapshot(snapshot.epoch + 1, listOf(group))
                            }
                            waiting.toList().also { waiting.clear() }
                        }
                        release(binding.unregister)
                        actions.forEach { waiter ->
                            if (!retired) protectHost(if (success) waiter.ready else waiter.failed)
                        }
                    }
                }, observer, android.os.SystemClock.uptimeMillis())
            }
        }

        fun dispatch(action: () -> Unit) {
            synchronized(waiting) {
                if (!active()) return
                binderExecutor.execute {
                    if (!active()) return@execute
                    try {
                        action()
                    } catch (failure: Throwable) {
                        if (failure is VirtualMachineError) throw failure
                        finish(Access.Failed())
                    }
                }
            }
        }
        observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                protectHost { dispatch { finish(read(context)) } }
            }
        }
        val unregister = { context.contentResolver.unregisterContentObserver(observer) }
        attachObserver(observer, unregister)

        fun attempt(retry: Int) {
            val initial = read(context)
            if (initial != Access.Pending && !(initial is Access.Failed && initial.retryAccess)) {
                finish(initial)
                return
            }
            if (initial == Access.Pending && registerPendingObserver(
                    observer, { context.contentResolver.registerContentObserver(uri, false, observer) }, unregister,
                )) {
                // 登録と最初の読み取りの間に発生した通知を取りこぼさない。待機継続は準備中だけ。
                if (active()) finish(read(context))
                return
            }
            if (!active()) return
            if (retry == 0) protectHost { ConfigurationAccess.request(context) }
            if (retry >= 5) {
                finish(Access.Failed())
                return
            }
            synchronized(waiting) {
                if (active()) main.postDelayed({
                    protectHost { dispatch { attempt(retry + 1) } }
                }, observer, 250L shl retry)
            }
        }
        main.postAtTime({ protectHost { finish(Access.Failed()) } }, observer, deadline)
        dispatch { attempt(0) }
    }

    /** 検証済みの契約がすべて成立する場合のみ版の制限を緩める。 */
    fun provenTarget(loader: ClassLoader?): Boolean {
        if (!prepared) return false
        val data = group(loader)?.bindings ?: return false
        return data.isNotEmpty() && data.values.all { it != null }
    }

    fun provenClass(loader: ClassLoader?, name: String): Boolean =
        prepared && group(loader)?.bindings?.get("C:$name") != null

    fun provenBinding(loader: ClassLoader?, key: String): String? =
        if (prepared) group(loader)?.bindings?.get(key) else null

    private val owners = WeakHashMap<ClassLoader, Pair<Long, Group?>>()

    private fun group(loader: ClassLoader?): Group? {
        if (loader == null) return null
        val current = snapshot
        synchronized(owners) {
            owners[loader]
                ?.takeIf { it.first == current.epoch }
                ?.let {
                    check(it.second?.ambiguous != true) { "Ambiguous APK classloader" }
                    return it.second
                }
        }
        val text = loader.toString()
        val matches = current.groups.filter { it.paths.any { path -> text.contains(path) } }
        // 別のプラグインの同名クラスや曖昧なローダーは使わない。
        val found =
            if (matches.size > 1) Group(emptyList(), emptyMap(), true) else matches.singleOrNull()
        synchronized(owners) { owners[loader] = current.epoch to found }
        check(found?.ambiguous != true) { "Ambiguous APK classloader" }
        return found
    }

    fun findClass(name: String?, initialize: Boolean, loader: ClassLoader?): Class<*> {
        if (name == null) throw NullPointerException("name")
        if (name.startsWith("[")) {
            var dimensions = 0
            while (name.getOrNull(dimensions) == '[') dimensions++
            if (name.getOrNull(dimensions) == 'L' && name.endsWith(';')) {
                val component =
                    findClass(name.substring(dimensions + 1, name.length - 1), false, loader)
                return java.lang.reflect.Array.newInstance(component, *IntArray(dimensions))
                    .javaClass
            }
        }
        val existing =
            try {
                Class.forName(name, false, loader)
            } catch (_: ClassNotFoundException) {
                null
            }
        val requested = group(loader)
        val source =
            if (requested?.bindings?.containsKey("C:$name") == true) requested
            else existing?.let { group(it.classLoader) } ?: requested
        if (source != null) {
            val key = "C:$name"
            if (source.bindings.containsKey(key)) {
                val actual =
                    source.bindings[key]
                        ?: throw ClassNotFoundException("Unproven updated class: $name")
                val resolved = Class.forName(actual, false, loader)
                // 改名されたクラスが別の APK の親ローダー側と衝突する場合を除外する。
                // 同名のままの共有依存は通常の委譲を維持する。
                if (actual != name && group(resolved.classLoader) !== source) {
                    throw ClassNotFoundException("Updated class belongs to another APK: $name")
                }
                return if (initialize) Class.forName(actual, true, loader) else resolved
            }
        }
        if (existing != null) return if (initialize) Class.forName(name, true, loader) else existing
        val candidates =
            snapshot.groups
                .mapNotNull { candidate ->
                    val actual = candidate.bindings["C:$name"] ?: return@mapNotNull null
                    val type =
                        try {
                            Class.forName(actual, false, loader)
                        } catch (_: ClassNotFoundException) {
                            return@mapNotNull null
                        }
                    if (group(type.classLoader) !== candidate) null else type
                }
                .distinct()
        val type =
            candidates.singleOrNull()
                ?: throw ClassNotFoundException("Missing or ambiguous updated class: $name")
        return if (initialize) Class.forName(type.name, true, loader) else type
    }

    fun findClass(name: String?): Class<*> =
        findClass(name, true, DexSymbols::class.java.classLoader)

    fun findClass(name: String?, loader: ClassLoader?): Class<*> = findClass(name, false, loader)

    fun logicalName(type: Class<*>): String {
        if (!type.isArray) return group(type.classLoader)?.classes?.get(type.name) ?: type.name
        var component = type
        var dimensions = 0
        while (component.isArray) {
            dimensions++
            component = component.componentType!!
        }
        return if (component.isPrimitive) type.name
        else "[".repeat(dimensions) + "L" + logicalName(component) + ";"
    }

    private fun symbolType(type: Class<*>): String =
        if (type.isArray) symbolType(type.componentType!!) + "[]" else logicalName(type)

    private fun methodKey(owner: Class<*>, name: String, params: Array<out Class<*>?>): String =
        "M:${logicalName(owner)}#$name(${params.joinToString(",") { symbolType(it ?: throw NullPointerException("parameter type")) }})"

    private fun methodName(owner: Class<*>, name: String, params: Array<out Class<*>?>): String {
        val data = group(owner.classLoader)?.bindings ?: return name
        val key = methodKey(owner, name, params)
        return if (data.containsKey(key))
            data[key] ?: throw NoSuchMethodException("Unproven updated method: $key")
        else name
    }

    fun declaredMethod(owner: Class<*>, name: String?, vararg params: Class<*>?): Method =
        if (name == null) throw NullPointerException("name")
        else if (params.any { it == null }) owner.getDeclaredMethod(name, *params)
        else owner.getDeclaredMethod(methodName(owner, name, params), *params)

    fun publicMethod(owner: Class<*>, name: String?, vararg params: Class<*>?): Method {
        if (name == null) throw NullPointerException("name")
        if (params.any { it == null }) return owner.getMethod(name, *params)
        val visited = mutableSetOf<Class<*>>()
        val pending = java.util.ArrayDeque<Class<*>>()
        pending.add(owner)
        while (pending.isNotEmpty()) {
            val type = pending.removeFirst()
            if (!visited.add(type)) continue
            val actual = methodName(type, name, params)
            if (actual != name) return owner.getMethod(actual, *params)
            type.superclass?.let(pending::add)
            type.interfaces.forEach(pending::add)
        }
        return owner.getMethod(name, *params)
    }

    private fun fieldName(owner: Class<*>, name: String): String {
        val data = group(owner.classLoader)?.bindings ?: return name
        val key = "F:${logicalName(owner)}#$name"
        return if (data.containsKey(key))
            data[key] ?: throw NoSuchFieldException("Unproven updated field: $key")
        else name
    }

    fun declaredField(owner: Class<*>, name: String?): Field =
        if (name == null) throw NullPointerException("name")
        else owner.getDeclaredField(fieldName(owner, name))

    fun publicField(owner: Class<*>, name: String?): Field {
        if (name == null) throw NullPointerException("name")
        val visited = mutableSetOf<Class<*>>()
        fun translated(type: Class<*>): String? {
            if (!visited.add(type)) return null
            val actual = fieldName(type, name)
            if (actual != name) return actual
            for (contract in type.interfaces) translated(contract)?.let {
                return it
            }
            return type.superclass?.let(::translated)
        }
        translated(owner)?.let {
            return owner.getField(it)
        }
        return owner.getField(name)
    }

    /** 検証済みの名前に変換してから、呼び出し側で多重定義と型変換を解決する。 */
    fun invocationName(owner: Class<*>, name: String, parameterCount: Int): String {
        var current: Class<*>? = owner
        while (current != null) {
            val group = group(current.classLoader)
            val names = group?.invocations?.get("M:${logicalName(current)}#$name#$parameterCount")
            if (names != null) {
                check(names.size == 1 && names.single() != null) {
                    "Unproven or ambiguous invocation"
                }
                return names.single()!!
            }
            current = current.superclass
        }
        return name
    }

    fun memberName(member: Member): String {
        val data = group(member.declaringClass.classLoader) ?: return member.name
        val prefix = if (member is Method) "M:" else "F:"
        val suffix =
            if (member is Method) "(${member.parameterTypes.joinToString(",") { symbolType(it) }})"
            else ""
        val legacy = data.members[prefix + member.declaringClass.name + "#" + member.name + suffix]
        check(legacy != "!ambiguous") { "Ambiguous updated member" }
        if (legacy != null) return legacy
        val key = prefix + logicalName(member.declaringClass) + "#" + member.name + suffix
        check(!data.bindings.containsKey(key) || data.bindings[key] != null) {
            "Unproven updated member"
        }
        return member.name
    }
}

fun Class<*>.compatibleDeclaredMethod(name: String?, vararg params: Class<*>?): Method =
    DexSymbols.declaredMethod(this, name, *params)

fun Class<*>.compatibleMethod(name: String?, vararg params: Class<*>?): Method =
    DexSymbols.publicMethod(this, name, *params)

fun Class<*>.compatibleDeclaredField(name: String?): Field = DexSymbols.declaredField(this, name)

fun Class<*>.compatibleField(name: String?): Field = DexSymbols.publicField(this, name)

fun ClassLoader.compatibleClass(name: String?): Class<*> = DexSymbols.findClass(name, false, this)

fun Class<*>.compatibleName(): String = DexSymbols.logicalName(this)

fun File.compatibleName(): String = name

fun java.lang.Thread.compatibleName(): String = name

fun java.lang.Package.compatibleName(): String = name

fun Member.compatibleName(): String = DexSymbols.memberName(this)

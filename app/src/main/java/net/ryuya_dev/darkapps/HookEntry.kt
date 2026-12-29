package net.ryuya_dev.darkapps

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.app.Dialog
import android.app.Instrumentation
import android.content.Context
import android.content.pm.PackageInfo
import android.content.res.ColorStateList
import android.content.res.Resources
import android.content.res.Resources.Theme
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.webkit.WebView
import android.widget.ImageView
import android.widget.TextView
import dev.ryuya.xposedkit.AutoDeoptSession
import dev.ryuya.xposedkit.CancelHandle
import dev.ryuya.xposedkit.HookTransaction
import dev.ryuya.xposedkit.HotReloadGate
import dev.ryuya.xposedkit.InlineDeoptimizer
import dev.ryuya.xposedkit.PendingOldHooks
import dev.ryuya.xposedkit.ProcessGuards
import dev.ryuya.xposedkit.snapshotElements
import net.ryuya_dev.darkapps.compat.DexSymbols
import net.ryuya_dev.darkapps.compat.PovoBindings
import net.ryuya_dev.darkapps.compat.SesameBindings
import net.ryuya_dev.darkapps.compat.compatibleDeclaredMethod
import net.ryuya_dev.darkapps.compat.compatibleField
import net.ryuya_dev.darkapps.compat.compatibleName
import net.ryuya_dev.darkapps.startup.FirstUnlockGate
import io.github.libxposed.api.XposedInterface.ExceptionMode
import io.github.libxposed.api.XposedInterface.Hooker
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.HotReloadedParam
import io.github.libxposed.api.XposedModuleInterface.HotReloadingParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import java.lang.ref.WeakReference
import java.lang.reflect.Constructor
import java.lang.reflect.Executable
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.WeakHashMap

/** 対応アプリのメインプロセスで外観に関するフックだけを登録する。 */
class HookEntry : XposedModule() {
    private companion object {
        const val CONNECTION_TIMEOUT_MS = 20_000L
    }

    private val connection = HostConnection(android.os.SystemClock::uptimeMillis)
    private val main = Handler(Looper.getMainLooper())
    private val callbacks = Handler(Looper.getMainLooper())
    private val hotReloadGate = HotReloadGate { error ->
        log(Log.WARN, "DarkAppTools", "ホットリロード退避の後処理に失敗しました", error)
    }
    private val firstUnlock = FirstUnlockGate(hotReloadGate)
    private val pendingOldHooks = PendingOldHooks { error ->
        log(Log.WARN, "DarkAppTools", "旧世代フックの解除に失敗しました", error)
    }
    @Volatile private var appearance: HostAppearance? = null
    private var app: SupportedApp? = null
    private var hostLoader: ClassLoader? = null
    private var lifecycleInstalled = false
    private var installed = false
    private var retireCleanupRegistered = false
    private var pendingActivity = WeakReference<Activity>(null)
    private var reconnectState: Array<*>? = null
    private var savedState: Array<*>? = null
    private var ugreenBindingQueued = false
    private val drawingTransactions = mutableListOf<HookTransaction>()
    private val hookedMethods = linkedSetOf<Method>()
    private val deoptSessions = mutableMapOf<AutoDeoptSession, CancelHandle>()
    private val sesameWebViews = Collections.newSetFromMap(WeakHashMap<WebView, Boolean>())
    private val sesamePageCallbacks = mutableSetOf<Method>()

    override fun onPackageReady(param: PackageReadyParam) {
        if (lifecycleInstalled || hotReloadGate.isRetired) return
        val packageName = param.packageName
        if (!ProcessGuards.isEligibleAppProcess(
                packageName = packageName,
                processName = Application.getProcessName(),
                isFirstPackage = param.isFirstPackage,
                requireMainProcess = true,
            )) return
        app = SupportedApp.find(packageName) ?: return
        hostLoader = param.classLoader
        registerRetireCleanups()
        lifecycleInstalled = installLifecycle(initial = true)
    }

    private fun registerRetireCleanups() {
        if (retireCleanupRegistered) return
        hotReloadGate.track()
        retireCleanupRegistered = true
        hotReloadGate.addRetireAction {
            synchronized(callbacks) {
                connection.cancel()
                callbacks.removeCallbacksAndMessages(null)
            }
            pendingActivity.clear()
            appearance?.retire()
            pendingOldHooks.unhookAll()
        }
        hotReloadGate.addRequiredRetireAction { CrashGuard.retire() }
        hotReloadGate.addRequiredRetireAction { DexSymbols.retire() }
    }

    override fun onHotReloading(param: HotReloadingParam): Boolean =
        MainThreadReload.run(main) handOff@{
            val state = savedState ?: appearance?.let { arrayOf(it.context, it.exportRoots()) }
                ?: reconnectState ?: return@handOff false
            val host = state.firstOrNull() as? Context ?: return@handOff false
            if (ProcessGuards.isIsolatedProcess() || Application.getProcessName() != host.packageName)
                return@handOff false
            // 必須解除の再試行時は保存ラムダが実行されないため、新しい要求にも引き継ぐ。
            if (hotReloadGate.isRetired) param.setSavedInstanceState(state)
            hotReloadGate.tryRetire {
                param.setSavedInstanceState(state)
                savedState = state
            }
        }

    override fun onHotReloaded(param: HotReloadedParam) {
        pendingOldHooks.track(param.oldHookHandles)
        pendingOldHooks.unhookAfter {
            val state = param.savedInstanceState as? Array<*> ?: return
            val host = state.getOrNull(0) as? Context ?: return
            if (state.getOrNull(1) !is Array<*> || ProcessGuards.isIsolatedProcess() ||
                param.processName != host.packageName || Application.getProcessName() != host.packageName
            ) return
            val supported = SupportedApp.find(host.packageName) ?: return
            protectHost {
                check(MainThreadReload.run(main) {
                    registerRetireCleanups()
                    reconnectState = state
                    pendingOldHooks.unhookAll()
                    hostLoader = host.classLoader
                    app = supported
                    lifecycleInstalled = installLifecycle(initial = false)
                    if (lifecycleInstalled) initialize(host)
                    lifecycleInstalled
                })
            }
        }
    }

    /** ライフサイクルだけを維持し、準備失敗後も次の画面表示から再接続できるようにする。 */
    private fun installLifecycle(initial: Boolean) = feature(drawing = false) { intercept ->
        if (initial) intercept(
            Application::class.java.compatibleDeclaredMethod("attach", Context::class.java),
            Hooker { chain ->
                val result = chain.proceed()
                protectHost { initialize(chain.getArg(0) as Context) }
                result
            },
        )
        intercept(
            Instrumentation::class.java.compatibleDeclaredMethod(
                "callActivityOnCreate", Activity::class.java, Bundle::class.java,
            ),
            Hooker { chain ->
                val activity = chain.getArg(0) as Activity
                protectHost {
                    if (appearance == null) initialize(activity)
                    appearance?.prepare(activity)
                }
                val result = chain.proceed()
                protectHost { appearance?.activityCreated(activity) ?: rememberActivity(activity) }
                result
            },
        )
        intercept(
            Instrumentation::class.java.compatibleDeclaredMethod("callActivityOnResume", Activity::class.java),
            Hooker { chain ->
                val result = chain.proceed()
                val activity = chain.getArg(0) as Activity
                protectHost {
                    val host = appearance
                    if (host == null) {
                        rememberActivity(activity)
                        initialize(activity)
                    } else {
                        host.window(activity.window)
                        if (host.dark()) installUgreenHooks(host)
                    }
                }
                result
            },
        )
    }

    private fun installHooks(): Boolean = feature { intercept ->
        if (app == SupportedApp.SESAME) {
            intercept(
                WebView::class.java.compatibleDeclaredMethod("loadUrl", String::class.java),
                Hooker { chain ->
                    appearance?.prepareWebNavigation(chain.getThisObject() as WebView)
                    chain.proceed()
                },
            )
        }
        intercept(Dialog::class.java.compatibleDeclaredMethod("show"), Hooker { chain ->
            val result = chain.proceed()
            appearance?.window((chain.getThisObject() as Dialog).window)
            result
        })
        for (arg in arrayOf(Int::class.javaPrimitiveType, ColorStateList::class.java)) {
            intercept(TextView::class.java.compatibleDeclaredMethod("setTextColor", arg), Hooker { chain ->
                val result = chain.proceed()
                appearance?.style(chain.getThisObject() as View)
                result
            })
        }
        if (app == SupportedApp.POVO) {
            intercept(View::class.java.compatibleDeclaredMethod("onAttachedToWindow"), Hooker { chain ->
                val result = chain.proceed()
                val view = chain.getThisObject() as View
                val host = appearance
                if (host != null && host.nativeViews.profileContent(view)) host.style(view)
                result
            })
            val restyle = Hooker { chain ->
                val result = chain.proceed()
                val view = chain.getThisObject() as View
                if (view.isAttachedToWindow) appearance?.style(view)
                result
            }
            intercept(View::class.java.compatibleDeclaredMethod("setBackgroundColor", Int::class.javaPrimitiveType), restyle)
            intercept(View::class.java.compatibleDeclaredMethod("setBackgroundDrawable", Drawable::class.java), restyle)
            intercept(View::class.java.compatibleDeclaredMethod("setBackgroundTintList", ColorStateList::class.java), restyle)
            intercept(ImageView::class.java.compatibleDeclaredMethod("setImageDrawable", Drawable::class.java), restyle)
        }
    }

    @SuppressLint("SoonBlockedPrivateApi")
    private fun installDrawableHook(): Boolean {
        val internal = feature { intercept ->
            val implementation = DexSymbols.findClass("android.content.res.ResourcesImpl")
            intercept(
                implementation.compatibleDeclaredMethod(
                    "loadDrawable", Resources::class.java, TypedValue::class.java,
                    Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Theme::class.java,
                ),
                Hooker { chain ->
                    val result = chain.proceed() as Drawable?
                    mapDrawable(chain.getArg(0) as Resources, chain.getArg(2) as Int, result)
                },
            )
        }
        if (internal) return true
        return feature { intercept ->
            intercept(
                Resources::class.java.compatibleDeclaredMethod("getDrawable", Int::class.javaPrimitiveType, Theme::class.java),
                Hooker { chain ->
                    val result = chain.proceed() as Drawable?
                    mapDrawable(chain.getThisObject() as Resources, chain.getArg(0) as Int, result)
                },
            )
        }
    }

    private fun mapDrawable(resources: Resources, id: Int, original: Drawable?): Drawable? {
        val host = appearance?.takeIf { it.dark() } ?: return original
        val artwork = host.artwork.map(resources, id, original)
        val drawable = host.ugreen?.drawable(resources, id, artwork) ?: artwork
        return host.icons.map(resources, id, drawable)
    }

    private fun rememberActivity(activity: Activity) {
        if (activity.packageName == app?.packageName) pendingActivity = WeakReference(activity)
    }

    private fun initialize(context: Context) {
        val target = app ?: return
        if (installed || connection.pending || hotReloadGate.isRetired ||
            ProcessGuards.isIsolatedProcess() || context.packageName != target.packageName ||
            Application.getProcessName() != target.packageName
        ) return
        firstUnlock.run(context) {
            if (installed || connection.pending || hotReloadGate.isRetired) return@run
            val host = context.applicationContext ?: context
            val token = connection.begin(CONNECTION_TIMEOUT_MS)
            val timeout = Runnable { protectHost { abort(token) } }
            callbacks.postDelayed(timeout, CONNECTION_TIMEOUT_MS)
            loadSettings(host, target, token, timeout, 0)
        }
    }

    private fun active(token: Long) = !hotReloadGate.isRetired && connection.active(token)

    private fun post(token: Long, delay: Long = 0L, action: () -> Unit) {
        // 退避時のキュー消去と同じロックで、旧ワーカーからの遅延登録を拒否する。
        synchronized(callbacks) {
            if (!active(token)) return
            callbacks.postDelayed({
                if (active(token)) protectHost {
                    try {
                        action()
                    } catch (failure: Throwable) {
                        if (connection.pending) abort(token)
                        throw failure
                    }
                }
            }, delay)
        }
    }

    private fun loadSettings(context: Context, target: SupportedApp, token: Long, timeout: Runnable, retry: Int) {
        CrashGuard.submit {
            if (!active(token)) return@submit
            try {
                val settings = readHostSettings(context, target)
                val info = context.packageManager.getPackageInfo(target.packageName, 0)
                if (!active(token)) return@submit
                val guard = CrashGuard(context, settings.reset, info, { active(token) }) {
                    post(token) { appearance?.stop("blocked") }
                }
                post(token) {
                    val ready = {
                        post(token) { initializePrepared(context, target, token, timeout, info, settings, guard) }
                    }
                    if (target == SupportedApp.UGREEN || !guard.allowed()) ready()
                    else DexSymbols.whenPrepared(
                        context, info, requireProof = reconnectState != null,
                        onFailure = { post(token) { abort(token) } }, action = ready,
                    )
                }
            } catch (_: ConfigurationUnavailableException) {
                if (!active(token)) return@submit
                if (retry == 0 || retry == 2) protectHost { ConfigurationAccess.request(context) }
                post(token, 250L shl minOf(retry, 3)) { loadSettings(context, target, token, timeout, retry + 1) }
            } catch (failure: Throwable) {
                post(token) { abort(token) }
                throw failure
            }
        }
    }

    private fun abort(token: Long) {
        synchronized(callbacks) {
            if (!connection.cancel(token)) return
            callbacks.removeCallbacksAndMessages(null)
        }
        DexSymbols.abortPendingAccess()
        appearance?.retire()
        appearance = null
        installed = false
        ugreenBindingQueued = false
        pendingActivity.clear()
        releaseDrawing()
    }

    private fun releaseDrawing() {
        sesamePageCallbacks.clear()
        drawingTransactions.asReversed().forEach { it.releaseAll() }
        drawingTransactions.clear()
        hookedMethods.clear()
        synchronized(deoptSessions) {
            deoptSessions.entries.removeAll { (session, registration) ->
                if (!session.awaitRetire(0L)) return@removeAll false
                registration.cancel()
                true
            }
        }
    }

    private fun initializePrepared(
        context: Context, target: SupportedApp, token: Long, timeout: Runnable,
        info: PackageInfo, settings: HostSettings, guard: CrashGuard,
    ) {
        if (!connection.pending || !active(token) || !lifecycleInstalled) return
        val needsDrawing = guard.allowed() && settings.requestsDark(context)
        if (needsDrawing && (!installHooks() || !installDrawableHook() || !active(token))) {
            abort(token)
            return
        }
        val host = HostAppearance(
            context = context,
            app = target,
            packageInfo = info,
            enabled = settings.enabled,
            requestedDark = needsDrawing,
            guard = guard,
            active = { active(token) },
            post = { post(token, action = it) },
            clearWebStyles = ::clearWebStyles,
            releaseDrawing = { post(token) { releaseDrawing() } },
            observeSesameWebView = ::observeSesameWebView,
        )
        appearance = host
        if (host.dark()) {
            if (target == SupportedApp.POVO) feature { installListBinding(context.classLoader, it) }
            if (target == SupportedApp.SESAME) feature { installSesameAppearanceBinding(host, it) }
            host.ugreen?.let { ugreen ->
                feature { ugreen.installReactHooks(context.classLoader, it, ::reportUgreenUnavailable) }
            }
            scheduleDeopt(context, "darkapps_${target.name.lowercase()}_core", hookedMethods.toList())
            installUgreenHooks(host)
        } else {
            releaseDrawing()
        }
        pendingActivity.get()?.takeUnless { it.isDestroyed || it.isFinishing }?.let { activity ->
            host.prepare(activity)
            host.activityCreated(activity)
            if (target == SupportedApp.SESAME && host.dark() && reconnectState == null) {
                post(token) {
                    if (host.dark() && !activity.isDestroyed && !activity.isFinishing) activity.recreate()
                }
            }
        }
        pendingActivity.clear()
        val roots = reconnectState?.getOrNull(1) as? Array<*>
        if (roots != null) host.restoreRoots(roots)
        if (!connection.complete(token)) {
            abort(token)
            return
        }
        callbacks.removeCallbacks(timeout)
        installed = true
        reconnectState = null
        if (roots != null) log(4, "DarkAppTools", "ONEUI_MODS_HOT_RELOAD package=${BuildConfig.APPLICATION_ID} " +
            "version=${BuildConfig.VERSION_CODE} pid=${Process.myPid()}")
    }

    private fun reportUgreenUnavailable(component: String) {
        log(5, "DarkAppTools", "UGREEN appearance unavailable: " + component)
    }

    private fun installUgreenHooks(host: HostAppearance) {
        val ugreen = host.ugreen ?: return
        if (ugreenBindingQueued) return
        ugreenBindingQueued = true
        val context = host.context
        DexSymbols.whenPrepared(context, host.packageInfo, requireProof = true, onFailure = {
            if (appearance === host) ugreenBindingQueued = false
        }) {
            if (hotReloadGate.isRetired || appearance !== host || !host.dark()) return@whenPrepared
            val before = hookedMethods.toSet()
            feature { ugreen.installProfileHooks(context, it, ::reportUgreenUnavailable) }
            feature { ugreen.installAccountHooks(context, host.packageInfo.longVersionCode, it, ::reportUgreenUnavailable) }
            val added = hookedMethods.filter { it !in before }
            if (added.isNotEmpty()) scheduleDeopt(context, "darkapps_ugreen_profile", added)
            host.restoreRoots(host.exportRoots())
        }
    }

    private fun clearWebStyles() {
        sesameWebViews.snapshotElements().forEach { view -> protectHost { SesameWebAppearance.remove(view) } }
        sesameWebViews.clear()
    }

    private fun observeSesameWebView(view: WebView) {
        if (appearance?.dark() != true || view in sesameWebViews) return
        val callback = view.webViewClient.javaClass.getMethod(
            "onPageFinished", WebView::class.java, String::class.java,
        )
        if (callback !in sesamePageCallbacks) {
            val registered = feature { intercept ->
                intercept(callback, Hooker { chain ->
                    val result = chain.proceed()
                    val web = chain.getArg(0) as? WebView
                    if (appearance?.dark() == true && web != null && web in sesameWebViews)
                        SesameWebAppearance.apply(web)
                    result
                })
            }
            if (!registered) return
            sesamePageCallbacks.add(callback)
            appearance?.context?.let { scheduleDeopt(it, "darkapps_sesame_web", listOf(callback)) }
        }
        sesameWebViews.add(view)
        SesameWebAppearance.apply(view)
    }

    private fun installSesameAppearanceBinding(host: HostAppearance, intercept: (Executable, Hooker) -> Unit) {
        try {
            val loader = host.context.classLoader
            val (stateName, methodName) = if (DexSymbols.provenClass(loader, SesameBindings.APPEARANCE_STATE)) {
                val method = DexSymbols.provenBinding(loader, SesameBindings.APPEARANCE_APPLY) ?: return
                SesameBindings.APPEARANCE_STATE to method
            } else {
                val info = host.packageInfo
                reviewedSesameAppearanceBinding(info.longVersionCode, info.versionName) ?: return
            }
            val state = DexSymbols.findClass(stateName, loader)
            val activity = DexSymbols.findClass("co.candyhouse.app.SesameActivity", loader)
            val setters = activity.declaredMethods.filter { method ->
                method.name == methodName && method.parameterTypes.contentEquals(arrayOf(state)) &&
                    method.returnType == Void.TYPE && Modifier.isPublic(method.modifiers) &&
                    !Modifier.isStatic(method.modifiers)
            }
            if (setters.size != 1) {
                log(5, "DarkAppTools", "Sesame appearance method signature changed")
                return
            }
            val contract = resolveSesameStateContract(state) ?: return
            intercept(setters.single(), Hooker { chain ->
                val original = chain.getArg(0)
                val current = appearance
                val adapted = if (current?.dark() == true && original != null) contract.darkState(original) else null
                val result = if (adapted != null && adapted !== original) {
                    chain.proceed(arrayOf(adapted))
                } else chain.proceed()
                if (current?.dark() == true)
                    current.window((chain.getThisObject() as Activity).window)
                result
            })
            // onCreate 後に設定の読み取りが許可された場合、セサミはルートビューをライト配色で描画済み。
            // 確認済みの外観適用メソッドをもう一度だけ呼び出す。
            pendingActivity.get()?.takeUnless { it.isDestroyed || it.isFinishing }
                ?.takeIf { activity.isInstance(it) }?.let { shown ->
                    val prefs = shown.getSharedPreferences("appearance", 0)
                    val cover = if (prefs.contains("cover")) prefs.getInt("cover", 0) else null
                    setters.single().invoke(shown, contract.darkState(savedCover = cover))
                }
            log(4, "DarkAppTools", "Sesame appearance system-bar binding installed")
        } catch (unavailable: ReflectiveOperationException) {
            log(5, "DarkAppTools", "Sesame appearance binding unavailable: " +
                unavailable.javaClass.simpleName + ": " + unavailable.message)
        }
    }

    private fun installListBinding(loader: ClassLoader?, intercept: (Executable, Hooker) -> Unit) {
        try {
            val adapter =
                DexSymbols.findClass(
                    PovoBindings.ADAPTER,
                    false,
                    loader,
                )
            for (method in adapter.getDeclaredMethods()) {
                val parameters = method.getParameterTypes()
                if (
                    (method.compatibleName() != "bindViewHolder") ||
                        parameters.size != 2 ||
                        parameters[1] != Int::class.javaPrimitiveType ||
                        method.returnType != Void.TYPE || Modifier.isStatic(method.modifiers) ||
                        !Modifier.isPublic(method.modifiers) || !Modifier.isFinal(method.modifiers)
                )
                    continue
                val itemView = parameters[0].compatibleField("itemView")
                if (itemView.type != View::class.java || Modifier.isStatic(itemView.modifiers)) continue
                // 画面外で先読みした行や再利用した行も、アダプターのバインド完了後に処理する。
                // 確認済みのホストではこの public final メソッドの名前は残るが、ホルダーの型名は短縮される。
                intercept(
                    method,
                    Hooker { chain ->
                        val result = chain.proceed()
                        appearance?.style(itemView.get(chain.getArg(0)) as View?)
                        result
                    },
                )
                return
            }
            log(
                5,
                "DarkAppTools",
                "List binding contract unavailable; using attached-view fallback",
            )
        } catch (unavailable: ReflectiveOperationException) {
            log(
                5,
                "DarkAppTools",
                "List binding contract unavailable; using attached-view fallback",
            )
        }
    }

    private fun feature(
        drawing: Boolean = true,
        register: ((Executable, Hooker) -> Unit) -> Unit,
    ): Boolean {
        val transaction = HookTransaction { log(Log.WARN, "DarkAppTools", "フック解除に失敗しました", it) }
        val methods = mutableListOf<Method>()
        val success = registerHooks(transaction, {
            log(Log.WARN, "DarkAppTools", "フック登録を取り消しました", it)
        }) {
            register { target, callback ->
                // 呼び出し側の任意機能探索用の例外処理に登録失敗を吸収させない。
                try {
                    val handle = hook(target)
                        .setId("dark-app-tools")
                        .setExceptionMode(ExceptionMode.PROTECTIVE)
                        .intercept { chain ->
                            hotReloadGate.invoke(chain) {
                                drawingOnly(!drawing || appearance?.dark() == true, { chain.proceed() }) {
                                    callback.intercept(chain)
                                }
                            }
                        }
                    transaction.addHook(handle)
                    if (target is Method) methods.add(target)
                    deoptimizeHookTarget(target)
                } catch (failure: Exception) {
                    throw RuntimeException("フック登録失敗", failure)
                }
            }
        }
        if (success) {
            if (drawing) drawingTransactions.add(transaction)
            hookedMethods.addAll(methods)
        }
        return success
    }

    private fun deoptimizeHookTarget(target: Executable) {
        val onError: (Executable, Throwable) -> Unit = { m, e ->
            log(Log.WARN, "DarkAppTools", "最適化解除に失敗しました: $m", e)
        }
        val name = target.declaringClass.name
        if (name.startsWith("android.") || name.startsWith("java.")) {
            // フレームワークは対象だけを同期処理し、アプリ側の呼び出し元は別スレッドで解析する。
            InlineDeoptimizer.deoptimizeExecutables(this, listOf(target), onError = onError)
        } else {
            InlineDeoptimizer.deoptimizeClasses(this, target.declaringClass, onError = onError)
        }
    }

    private fun scheduleDeopt(context: Context, feature: String, methods: Collection<Method>) {
        synchronized(deoptSessions) {
            if (hotReloadGate.isRetired || methods.isEmpty()) return
            val session = AutoDeoptSession(
                module = this,
                loader = hostLoader ?: context.classLoader,
                moduleInfo = runCatching { moduleApplicationInfo }.getOrNull(),
                moduleVersion = BuildConfig.VERSION_CODE,
                feature = feature,
                logTag = "DarkAppTools",
            )
            session.recordAll(methods)
            deoptSessions[session] = hotReloadGate.addRequiredRetireAction(session.asRetireHandle())
            session.scheduleCallGraph(context)
        }
    }
}

/** DexKit の結果が届く前は、確認済みの版に限り無名パッケージの型名と適用メソッド名を使う。 */
internal fun reviewedSesameAppearanceBinding(versionCode: Long, versionName: String?): Pair<String, String>? {
    if (versionName != "3.0.266") return null
    return when (versionCode) {
        956L -> "g8" to "d"
        978L -> "m1" to "h"
        else -> null
    }
}

internal fun adaptSesameCoverColor(cover: Any?): Any? =
    if (cover is Int && DarkPalette.background(cover) != cover) SesameAppearance.WEB_PAGE_BACKGROUND
    else cover

internal data class SesameStateContract(
    val constructor: Constructor<*>,
    val darkField: Field,
    val coverField: Field,
) {
    fun darkState(original: Any? = null, savedCover: Int? = null): Any {
        val cover = if (original != null) coverField.get(original) else savedCover
        val adaptedCover = adaptSesameCoverColor(cover)
        // ダーク表示に切り替わった後も、ライト表示時の白いカバーだけが残る場合がある。
        if (original != null && darkField.getBoolean(original) && adaptedCover == cover) return original
        return constructor.newInstance(
            true, SesameAppearance.WEB_PAGE_BACKGROUND, SesameAppearance.WEB_PAGE_BACKGROUND, adaptedCover,
        )
    }
}

/** 外観状態の型が一意に一致した場合だけ、非公開のコンストラクタとフィールドへのアクセスを許可する。 */
internal fun resolveSesameStateContract(state: Class<*>): SesameStateContract? {
    val signature = arrayOf(
        Boolean::class.javaPrimitiveType,
        Int::class.javaPrimitiveType,
        Int::class.javaPrimitiveType,
        Int::class.javaObjectType,
    )
    val constructor = state.declaredConstructors.singleOrNull {
        it.parameterTypes.contentEquals(signature)
    } ?: return null
    val fields = state.declaredFields
    val darkField = fields.singleOrNull { it.type == Boolean::class.javaPrimitiveType } ?: return null
    val coverField = fields.singleOrNull { it.type == Int::class.javaObjectType } ?: return null
    return SesameStateContract(
        constructor.apply { isAccessible = true },
        darkField.apply { isAccessible = true },
        coverField.apply { isAccessible = true },
    )
}

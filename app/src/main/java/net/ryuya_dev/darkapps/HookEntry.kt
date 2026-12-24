package net.ryuya_dev.darkapps

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.app.Dialog
import android.app.Instrumentation
import android.content.Context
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
import dev.ryuya.xposedkit.HookTransaction
import dev.ryuya.xposedkit.HotReloadGate
import dev.ryuya.xposedkit.InlineDeoptimizer
import dev.ryuya.xposedkit.PendingOldHooks
import dev.ryuya.xposedkit.ProcessGuards
import net.ryuya_dev.darkapps.compat.DexSymbols
import net.ryuya_dev.darkapps.compat.PovoBindings
import net.ryuya_dev.darkapps.compat.SesameBindings
import net.ryuya_dev.darkapps.compat.compatibleDeclaredMethod
import net.ryuya_dev.darkapps.compat.compatibleField
import net.ryuya_dev.darkapps.compat.compatibleName
import net.ryuya_dev.darkapps.startup.FirstUnlockGate
import io.github.libxposed.api.XposedInterface.Chain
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
    private var appearance: HostAppearance? = null
    private val firstUnlock = FirstUnlockGate()
    private var installed: Boolean = false
    private var app: SupportedApp? = null
    private var listBindingInstalled: Boolean = false
    private var sesameAppearanceInstalled = false
    private var pendingActivity = WeakReference<Activity>(null)
    private val main = Handler(Looper.getMainLooper())
    private val hotReloadGate = HotReloadGate { error ->
        log(Log.WARN, "DarkAppTools", "ホットリロード退避の後処理に失敗しました", error)
    }
    private val hookTransaction = HookTransaction { error ->
        log(Log.WARN, "DarkAppTools", "フック解除に失敗しました", error)
    }
    private val pendingOldHooks = PendingOldHooks { error ->
        log(Log.WARN, "DarkAppTools", "旧世代フックの解除に失敗しました", error)
    }
    private var retireCleanupRegistered = false
    private var hostLoader: ClassLoader? = null
    private val hookedMethods = Collections.synchronizedSet(LinkedHashSet<Method>())
    private val deoptSessions = Collections.synchronizedList(mutableListOf<AutoDeoptSession>())
    private val sesameWebViews = Collections.newSetFromMap(WeakHashMap<WebView, Boolean>())
    private val sesamePageCallbacks = mutableSetOf<Method>()
    private var reconnectState: Array<*>? = null
    private var ugreenBindingQueued = false
    private var settingsRetries = 0
    private var settingsRetryScheduled = false

    override fun onPackageReady(param: PackageReadyParam) {
        if (installed) return
        val packageName = param.packageName
        if (
            !ProcessGuards.isEligibleAppProcess(
                packageName = packageName,
                processName = Application.getProcessName(),
                isFirstPackage = param.isFirstPackage,
                requireMainProcess = true,
            )
        ) return
        app = SupportedApp.find(packageName) ?: return
        hostLoader = param.classLoader
        installed = true
        hotReloadGate.track()
        registerRetireCleanups()
        installHooks(initial = true)
    }

    private fun registerRetireCleanups() {
        if (retireCleanupRegistered) return
        retireCleanupRegistered = true
        hotReloadGate.addRetireAction { firstUnlock.cancel() }
        hotReloadGate.addRetireAction { retireDeoptSessions() }
        hotReloadGate.addRetireAction { DexSymbols.detachObserver() }
        hotReloadGate.addRetireAction { pendingOldHooks.unhookAll() }
    }

    override fun onHotReloading(param: HotReloadingParam): Boolean {
        return MainThreadReload.run(main) handOff@{
            val host = appearance
            if (host == null) {
                val pending = reconnectState ?: return@handOff false
                val retiredNow = hotReloadGate.tryRetire {
                    param.setSavedInstanceState(pending)
                    reconnectState = null
                }
                if (!retiredNow) return@handOff false
                main.removeCallbacksAndMessages(null)
                removeHooks()
                return@handOff true
            }
            if (ProcessGuards.isIsolatedProcess() || Application.getProcessName() != host.app.packageName)
                return@handOff false
            val retiredNow = hotReloadGate.tryRetire {
                param.setSavedInstanceState(arrayOf(host.context, host.exportRoots()))
            }
            if (!retiredNow) return@handOff false
            // ホストを引き継ぐ場合、この世代のフックは新世代が oldHookHandles から解除する。
            main.removeCallbacksAndMessages(null)
            sesameWebViews.toList().forEach(SesameWebAppearance::remove)
            sesameWebViews.clear()
            host.retire()
            return@handOff true
        }
    }

    override fun onHotReloaded(param: HotReloadedParam) {
        pendingOldHooks.track(param.oldHookHandles)
        pendingOldHooks.unhookAfter {
            val state = param.savedInstanceState as? Array<*> ?: return
            val host = state.getOrNull(0) as? Context ?: return
            if (
                ProcessGuards.isIsolatedProcess() ||
                    param.processName != host.packageName ||
                    Application.getProcessName() != host.packageName
            ) return
            val supported = SupportedApp.find(host.packageName) ?: return
            val roots = state.getOrNull(1) as? Array<*> ?: return
            check(MainThreadReload.run(main) {
                hotReloadGate.track()
                registerRetireCleanups()
                reconnectState = state
                pendingOldHooks.unhookAll()
                hostLoader = host.classLoader
                installed = true
                app = supported
                val attach = attach@{
                    if (hotReloadGate.isRetired || reconnectState !== state) return@attach
                    if (!installHooks(initial = false)) return@attach
                    reattach(host, roots, retries = 10)
                }
                if (supported == SupportedApp.UGREEN) attach()
                else DexSymbols.whenPrepared(host, requireProof = true, action = attach)
                true
            }) { "Dark App Tools host main thread was unavailable" }
        }
    }

    private fun reattach(host: Context, roots: Array<*>, retries: Int) {
        if (hotReloadGate.isRetired) return
        initializePrepared(host)
        val ready = appearance
        if (ready == null) {
            // パッケージ更新直後は設定 URI のアクセス権が一時的に失われることがある。
            if (retries > 0) main.postDelayed({ reattach(host, roots, retries - 1) }, 350L)
            else removeHooks()
            return
        }
        ready.restoreRoots(roots)
        reconnectState = null
        log(4, "DarkAppTools", "ONEUI_MODS_HOT_RELOAD package=${BuildConfig.APPLICATION_ID} " +
            "version=${BuildConfig.VERSION_CODE} pid=${Process.myPid()}")
    }

    private fun installHooks(initial: Boolean): Boolean {
        try {
            if (initial) intercept(
                Application::class.java.compatibleDeclaredMethod("attach", Context::class.java),
                Hooker { chain ->
                    val result = chain.proceed()
                    initialize(chain.getArg(0) as Context)
                    result
                },
            )
            intercept(
                Instrumentation::class
                    .java
                    .compatibleDeclaredMethod(
                        "callActivityOnCreate",
                        Activity::class.java,
                        Bundle::class.java,
                    ),
                Hooker { chain: Chain? ->
                    val activity: Activity? = chain!!.getArg(0) as Activity?
                    if (appearance == null) initialize(activity!!)
                    if (appearance != null) appearance!!.prepare(activity!!)
                    val result = chain!!.proceed()
                    val host = appearance
                    if (host != null) host.activityCreated(activity!!)
                    else rememberActivity(activity!!)
                    result
                },
            )
            intercept(
                Instrumentation::class
                    .java
                    .compatibleDeclaredMethod("callActivityOnResume", Activity::class.java),
                Hooker { chain: Chain? ->
                    val result = chain!!.proceed()
                    val activity: Activity? = chain!!.getArg(0) as Activity?
                    val host = appearance
                    if (host == null) {
                        rememberActivity(activity!!)
                        initialize(activity)
                    } else {
                        host.window(activity!!.window)
                        if (host.ugreen != null && host.dark()) DexSymbols.configure(host.context)
                    }
                    result
                },
            )
            if (app == SupportedApp.SESAME) {
                intercept(
                    WebView::class.java.compatibleDeclaredMethod("loadUrl", String::class.java),
                    Hooker { chain ->
                        appearance?.prepareWebNavigation(chain!!.getThisObject() as WebView)
                        chain!!.proceed()
                    },
                )
            }
            intercept(
                Dialog::class.java.compatibleDeclaredMethod("show"),
                Hooker { chain: Chain? ->
                    val result = chain!!.proceed()
                    if (appearance != null)
                        appearance!!.window((chain!!.getThisObject() as Dialog).getWindow())
                    result
                },
            )
            intercept(
                Resources::class
                    .java
                    .compatibleDeclaredMethod(
                        "getDrawable",
                        Int::class.javaPrimitiveType,
                        Theme::class.java,
                    ),
                Hooker { chain: Chain? ->
                    val result: Drawable? = chain!!.proceed() as Drawable?
                    if (appearance == null || !appearance!!.dark()) return@Hooker result
                    val resources = chain.getThisObject() as Resources
                    val id = chain.getArg(0) as Int
                    val host = appearance!!
                    val drawable = host.ugreen?.drawable(resources, id, result) ?: result
                    host.icons.map(resources, id, drawable)
                },
            )
            installDrawableHook()
            // Binding code can recolor a recycled row without a layout pass.
            for (arg in
                arrayOf<Class<*>?>(Int::class.javaPrimitiveType, ColorStateList::class.java)) {
                intercept(
                    TextView::class.java.compatibleDeclaredMethod("setTextColor", arg),
                    Hooker { chain: Chain? ->
                        val result = chain!!.proceed()
                        if (appearance != null) appearance!!.style(chain!!.getThisObject() as View?)
                        result
                    },
                )
            }
            // A list adapter can replace backgrounds or glyphs after layout without changing text.
            // Only attached povo views are revisited; partially constructed views stay untouched.
            intercept(
                View::class.java.compatibleDeclaredMethod("onAttachedToWindow"),
                Hooker { chain: Chain? ->
                    val result = chain!!.proceed()
                    val view: View? = chain!!.getThisObject() as View?
                    if (appearance != null && appearance!!.nativeViews.profileContent(view))
                        appearance!!.style(view)
                    result
                },
            )
            intercept(
                View::class
                    .java
                    .compatibleDeclaredMethod("setBackgroundColor", Int::class.javaPrimitiveType),
                Hooker { chain: Chain? ->
                    val result = chain!!.proceed()
                    restyleAttached(chain!!.getThisObject() as View)
                    result
                },
            )
            intercept(
                View::class
                    .java
                    .compatibleDeclaredMethod("setBackgroundDrawable", Drawable::class.java),
                Hooker { chain: Chain? ->
                    val result = chain!!.proceed()
                    restyleAttached(chain!!.getThisObject() as View)
                    result
                },
            )
            intercept(
                View::class
                    .java
                    .compatibleDeclaredMethod(
                        "setBackgroundTintList",
                        ColorStateList::class.java,
                    ),
                Hooker { chain: Chain? ->
                    val result = chain!!.proceed()
                    restyleAttached(chain!!.getThisObject() as View)
                    result
                },
            )
            intercept(
                ImageView::class
                    .java
                    .compatibleDeclaredMethod("setImageDrawable", Drawable::class.java),
                Hooker { chain: Chain? ->
                    val result = chain!!.proceed()
                    restyleAttached(chain!!.getThisObject() as View)
                    result
                },
            )
            hookTransaction.commit()
            return true
        } catch (unsupported: ReflectiveOperationException) {
            hookTransaction.rollback()
            retireDeoptSessions()
            hookedMethods.clear()
            log(
                6,
                "DarkAppTools",
                "Platform contract unavailable: " + unsupported.javaClass.getSimpleName(),
            )
            return false
        }
    }

    private fun restyleAttached(view: View) {
        if (app == SupportedApp.POVO && appearance != null && view.isAttachedToWindow())
            appearance!!.style(view)
    }

    /*
     * Vector permits hidden-API access in the scoped host; this is never called by the settings app.
     */
    @SuppressLint("SoonBlockedPrivateApi")
    private fun installDrawableHook() {
        try {
            val implementation = DexSymbols.findClass("android.content.res.ResourcesImpl")
            intercept(
                implementation.compatibleDeclaredMethod(
                    "loadDrawable",
                    Resources::class.java,
                    TypedValue::class.java,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Theme::class.java,
                ),
                Hooker { chain: Chain? ->
                    var result: Drawable? = chain!!.proceed() as Drawable?
                    if (appearance == null || !appearance!!.dark()) return@Hooker result
                    val resources: Resources? = chain!!.getArg(0) as Resources?
                    val id: Int = chain!!.getArg(2) as Int
                    val host = appearance!!
                    result = host.artwork.map(resources!!, id, result)
                    result = host.ugreen?.drawable(resources, id, result) ?: result
                    host.icons.map(resources, id, result)
                },
            )
        } catch (unavailable: ReflectiveOperationException) {
            log(5, "DarkAppTools", "Using native view fallback for drawable colors")
        }
    }

    private fun rememberActivity(activity: Activity) {
        if (activity.packageName == app?.packageName) pendingActivity = WeakReference(activity)
    }

    private fun initialize(context: Context) {
        val target = app ?: return
        if (
            hotReloadGate.isRetired ||
                ProcessGuards.isIsolatedProcess() ||
                context.packageName != target.packageName ||
                Application.getProcessName() != target.packageName
        ) return
        firstUnlock.run(context) {
            val host = context.applicationContext ?: context
            if (target == SupportedApp.UGREEN) initializePrepared(host)
            else DexSymbols.whenPrepared(host) { initializePrepared(host) }
        }
    }

    private fun initializePrepared(context: Context) {
        val target = app ?: return
        if (
            hotReloadGate.isRetired ||
                appearance != null ||
                target.packageName != context.packageName ||
                Application.getProcessName() != target.packageName
        ) return
        try {
            val host = HostAppearance(context, target, ::observeSesameWebView)
            appearance = host
            if (host.dark()) {
                if (target == SupportedApp.POVO) installListBinding(context.classLoader)
                if (target == SupportedApp.SESAME) installSesameAppearanceBinding(host)
                host.ugreen?.installReactHooks(host.context.classLoader, ::intercept, ::reportUgreenUnavailable)
                // 準備済みなら後続のフックもその場で登録されるため、先に共通分の対象を確定する。
                val coreMethods = synchronized(hookedMethods) { hookedMethods.toList() }
                scheduleDeopt(context, "darkapps_${target.name.lowercase()}_core", coreMethods)
                installUgreenHooks(host)
            }
            // Discovery or URI access can finish after the first activity is already drawing.
            // The launch theme must also be restored when the selected appearance is light.
            pendingActivity.get()?.takeUnless { it.isDestroyed || it.isFinishing }?.let { activity ->
                host.prepare(activity)
                host.activityCreated(activity)
                if (target == SupportedApp.SESAME && host.dark()) {
                    // A WebView created before the URI grant keeps its light color scheme.
                    // Recreate only this first activity so the new WebView reads the dark theme.
                    main.post {
                        if (!hotReloadGate.isRetired && !activity.isDestroyed && !activity.isFinishing)
                            activity.recreate()
                    }
                }
            }
            pendingActivity.clear()
        } catch (unavailable: ConfigurationUnavailableException) {
            if (target == SupportedApp.SESAME && settingsRetries == 0)
                Log.w("DarkAppTools", "Sesame initialization failed", unavailable)
            if (hotReloadGate.isRetired || settingsRetryScheduled || settingsRetries == 5) return
            if (settingsRetries == 0 || settingsRetries == 2)
                runCatching { ConfigurationAccess.request(context) }
            settingsRetryScheduled = true
            main.postDelayed({
                if (hotReloadGate.isRetired) return@postDelayed
                settingsRetryScheduled = false
                initializePrepared(context)
            }, 250L shl settingsRetries++)
            log(
                5,
                "DarkAppTools",
                "Configuration access requested: " + unavailable.javaClass.getSimpleName(),
            )
        } catch (unexpected: Exception) {
            // 設定プロバイダ以外の初期化例外では権限再要求ループを行わず、ログのみ残す。
            log(
                6,
                "DarkAppTools",
                "Host initialization aborted: " + unexpected.javaClass.getSimpleName(),
            )
        }
    }

    private fun reportUgreenUnavailable(component: String) {
        log(5, "DarkAppTools", "UGREEN appearance unavailable: " + component)
    }

    private fun installUgreenHooks(host: HostAppearance) {
        val ugreen = host.ugreen ?: return
        if (ugreenBindingQueued) return
        ugreenBindingQueued = true
        val context = host.context
        DexSymbols.whenPrepared(context) {
            if (hotReloadGate.isRetired || appearance !== host || !host.dark()) return@whenPrepared
            val before = synchronized(hookedMethods) { hookedMethods.toSet() }
            ugreen.installProfileHooks(context, ::intercept, ::reportUgreenUnavailable)
            ugreen.installAccountHooks(context, ::intercept, ::reportUgreenUnavailable)
            val added = synchronized(hookedMethods) { hookedMethods.filter { it !in before } }
            if (added.isNotEmpty()) scheduleDeopt(context, "darkapps_ugreen_profile", added)
            host.restoreRoots(host.exportRoots())
        }
    }

    private fun observeSesameWebView(view: WebView) {
        if (!sesameWebViews.add(view)) return
        val callback = view.webViewClient.javaClass.getMethod(
            "onPageFinished", WebView::class.java, String::class.java,
        )
        if (sesamePageCallbacks.add(callback)) {
            intercept(callback, Hooker { chain ->
                val result = chain!!.proceed()
                val web = chain.getArg(0) as? WebView
                if (web != null && web in sesameWebViews) SesameWebAppearance.apply(web)
                result
            })
            appearance?.context?.let { scheduleDeopt(it, "darkapps_sesame_web", listOf(callback)) }
        }
        // This also covers WebViews already showing a page when the module is hot-reloaded.
        SesameWebAppearance.apply(view)
    }

    private fun installSesameAppearanceBinding(host: HostAppearance) {
        if (sesameAppearanceInstalled) return
        try {
            val loader = host.context.classLoader
            val state = if (DexSymbols.provenClass(loader, SesameBindings.APPEARANCE_STATE)) {
                DexSymbols.findClass(SesameBindings.APPEARANCE_STATE, loader)
            } else {
                // The v956 appearance class is reviewed from its installed APK. Keep this
                // fallback exact-version scoped if semantic DexKit discovery is unavailable.
                val info = host.context.packageManager.getPackageInfo(host.app.packageName, 0)
                if (info.longVersionCode != 956L || info.versionName != "3.0.266") return
                // JADX prints classes in the default DEX package as "defpackage";
                // the actual descriptor in v956 is Lg8;.
                DexSymbols.findClass("g8", loader)
            }
            val activity = DexSymbols.findClass("co.candyhouse.app.SesameActivity", loader)
            val methodName = DexSymbols.provenBinding(loader, SesameBindings.APPEARANCE_APPLY)
                ?: run {
                    val info = host.context.packageManager.getPackageInfo(host.app.packageName, 0)
                    if (info.longVersionCode == 956L && info.versionName == "3.0.266") "d"
                    else return
                }
            val setters = activity.declaredMethods.filter { method ->
                method.name == methodName && method.parameterTypes.contentEquals(arrayOf(state)) &&
                    method.returnType == Void.TYPE && Modifier.isPublic(method.modifiers) &&
                    !Modifier.isStatic(method.modifiers)
            }
            if (setters.size != 1) {
                log(5, "DarkAppTools", "Sesame appearance method signature changed")
                return
            }
            val (constructor, darkField, coverField) = resolveSesameStateContract(state) ?: return
            intercept(setters.single(), Hooker { chain ->
                val original = chain!!.getArg(0)
                val current = appearance
                val result = if (current?.dark() == true && original != null && !darkField.getBoolean(original)) {
                    val cover = coverField.get(original)
                    val adapted = constructor.newInstance(
                        true, SesameAppearance.WEB_PAGE_BACKGROUND,
                        SesameAppearance.WEB_PAGE_BACKGROUND, cover,
                    )
                    chain.proceed(arrayOf(adapted))
                } else chain.proceed()
                if (current?.dark() == true)
                    current.window((chain.getThisObject() as Activity).window)
                result
            })
            sesameAppearanceInstalled = true
            // If the settings grant arrived after onCreate, Sesame has already painted its
            // root with the light appearance. Replay the reviewed presentation method once.
            pendingActivity.get()?.takeUnless { it.isDestroyed || it.isFinishing }
                ?.takeIf { activity.isInstance(it) }?.let { shown ->
                    val prefs = shown.getSharedPreferences("appearance", 0)
                    val cover = if (prefs.contains("cover")) prefs.getInt("cover", 0) else null
                    val adapted = constructor.newInstance(
                        true, SesameAppearance.WEB_PAGE_BACKGROUND,
                        SesameAppearance.WEB_PAGE_BACKGROUND, cover,
                    )
                    setters.single().invoke(shown, adapted)
                }
            log(4, "DarkAppTools", "Sesame appearance system-bar binding installed")
        } catch (unavailable: ReflectiveOperationException) {
            log(5, "DarkAppTools", "Sesame appearance binding unavailable: " +
                unavailable.javaClass.simpleName + ": " + unavailable.message)
        }
    }

    private fun installListBinding(loader: ClassLoader?) {
        if (listBindingInstalled) return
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
                // Run after the complete adapter binding, including offscreen prefetch/recycled
                // rows.
                // The reviewed host retains this public final method; its holder type is minified.
                intercept(
                    method,
                    Hooker { chain: Chain? ->
                        val result = chain!!.proceed()
                        if (appearance != null)
                            appearance!!.style(itemView.get(chain!!.getArg(0)) as View?)
                        result
                    },
                )
                listBindingInstalled = true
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

    private fun intercept(target: Executable, callback: Hooker) {
        val handle = hook(target)
            .setId("dark-app-tools")
            .setExceptionMode(ExceptionMode.PROTECTIVE)
            .intercept { chain -> hotReloadGate.invoke(chain) { callback.intercept(chain) } }
        hookTransaction.addHook(handle)
        if (target is Method) hookedMethods.add(target)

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
            deoptSessions.add(session)
            session.scheduleCallGraph(context)
        }
    }

    private fun retireDeoptSessions() {
        synchronized(deoptSessions) {
            deoptSessions.forEach { it.retire() }
            deoptSessions.clear()
        }
    }

    private fun removeHooks() {
        retireDeoptSessions()
        hookedMethods.clear()
        hookTransaction.releaseAll()
    }
}

internal data class SesameStateContract(
    val constructor: Constructor<*>,
    val darkField: Field,
    val coverField: Field,
)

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

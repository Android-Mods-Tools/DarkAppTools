package net.ryuya_dev.darkapps

import android.app.Activity
import android.content.Context
import android.content.pm.PackageInfo
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import android.view.ViewTreeObserver.OnGlobalLayoutListener
import android.view.Window
import android.view.WindowInsetsController
import android.webkit.WebView
import dev.ryuya.xposedkit.snapshotKeys
import dev.ryuya.xposedkit.snapshotPairs
import net.ryuya_dev.darkapps.compat.DexSymbols
import net.ryuya_dev.darkapps.compat.SesameBindings
import net.ryuya_dev.darkapps.compat.compatibleName
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.jvm.JvmField

/* 設定プロバイダへのアクセス失敗を他の初期化例外と区別するための専用例外。 */
internal class ConfigurationUnavailableException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)

internal data class HostSettings(val enabled: Boolean, val mode: String, val reset: Long) {
    fun requestsDark(context: Context): Boolean {
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return ThemeChoice.dark(enabled, mode, night == Configuration.UI_MODE_NIGHT_YES)
    }
}

/** 設定取得はホストの描画スレッドから切り離す。 */
internal fun readHostSettings(context: Context, app: SupportedApp): HostSettings {
    var enabled: Boolean = false
    var mode = ThemeChoice.SYSTEM
    var reset: Long = 0
    try {
        context.getContentResolver().query(app.uri()!!, null, null, null, null).use { cursor ->
            if (cursor == null || !cursor.moveToFirst()) {
                throw ConfigurationUnavailableException("Configuration not visible")
            }
            enabled = cursor.getInt(cursor.getColumnIndexOrThrow("enabled")) != 0
            mode = cursor.getString(cursor.getColumnIndexOrThrow("mode"))
            reset = cursor.getLong(cursor.getColumnIndexOrThrow("reset"))
        }
    } catch (unavailable: ConfigurationUnavailableException) {
        throw unavailable
    } catch (denied: SecurityException) {
        throw ConfigurationUnavailableException("Configuration access denied", denied)
    } catch (failure: RuntimeException) {
        throw ConfigurationUnavailableException("Configuration query failed", failure)
    }
    return HostSettings(enabled, mode, reset)
}

internal fun appearanceStatus(enabled: Boolean, requestedDark: Boolean, apply: () -> Boolean): String =
    when {
        !enabled -> "disabled"
        !requestedDark -> "light"
        apply() -> "dark"
        else -> "unsupported"
    }

/*
 * 対象アプリのプロセスごとに一つ作成する。画面の再生成を避けるため、設定は起動時に読み込む。
 */
internal class HostAppearance(
    context: Context,
    app: SupportedApp,
    val packageInfo: PackageInfo,
    enabled: Boolean,
    requestedDark: Boolean,
    private val guard: CrashGuard,
    private val active: () -> Boolean,
    private val post: (() -> Unit) -> Unit,
    private val clearWebStyles: () -> Unit,
    private val releaseDrawing: () -> Unit,
    observeSesameWebView: (WebView) -> Unit,
) {
    @JvmField val context: Context
    @JvmField val app: SupportedApp
    @JvmField val icons: NeutralIcons = NeutralIcons()
    @JvmField val nativeViews: NativeAppearance
    @JvmField val artwork: DeviceArtwork
    internal val ugreen = if (app == SupportedApp.UGREEN) UgreenAppearance(::dark) else null
    private class Watch(val tree: WeakReference<ViewTreeObserver>, val listener: OnGlobalLayoutListener)
    private val watched = WeakHashMap<View, Watch>()
    @Volatile private var darkEnabled: Boolean = false
    private var failures: Int = 0
    private var version: String? = null
    private var webAppearance = false
    private var sesameWebEdgeBackground = false
    private var stopped = false

    init {
        this.app = app
        if (app == SupportedApp.POVO) icons.foreground(DarkPalette.ICON)
        nativeViews = NativeAppearance(icons, app, ugreen?.let { it::styleCard }) { view ->
            if (dark()) {
                if (webAppearance) observeSesameWebView(view)
                ugreen?.feedbackAttached(view)
            }
        }
        artwork = DeviceArtwork(app)
        this.context =
            if (context.getApplicationContext() != null) context.getApplicationContext()
            else context
        initializeAppearance(context, app, enabled, requestedDark)
    }

    private fun initializeAppearance(context: Context, app: SupportedApp, enabled: Boolean, requestedDark: Boolean) {
        version = packageInfo.versionName
        webAppearance = app.usesWebAppearance(packageInfo.longVersionCode, version) ||
            (app == SupportedApp.SESAME && DexSymbols.provenClass(context.classLoader, SesameBindings.WEB_CLIENT))
        // DexKit で AppAppearance が検出された版または v956 以降の Sesame で WebView 背景色を同期する。
        sesameWebEdgeBackground = app == SupportedApp.SESAME && (
            DexSymbols.provenClass(context.classLoader, SesameBindings.APPEARANCE_STATE) ||
                packageInfo.longVersionCode >= 956L
        )
        if (!guard.allowed()) {
            stopped = true
            report("blocked")
            return
        }
        if (
            app != SupportedApp.UGREEN &&
                !app.accepts(packageInfo.getLongVersionCode(), version) &&
                !DexSymbols.provenTarget(context.classLoader)
        ) {
            stopped = true
            report("unsupported")
            return
        }
        val state = appearanceStatus(enabled, requestedDark) {
            guard.arm()
            applyTheme(this.context)
        }
        stopped = state == "unsupported"
        darkEnabled = state == "dark"
        report(state)
    }

    fun dark(): Boolean = darkEnabled && guard.allowed()

    fun prepare(activity: Activity) {
        if (!dark() || !activity.javaClass.compatibleName().startsWith(app.activityPrefix)) return
        if (!applyTheme(activity)) {
            stop("unsupported")
            return
        }
        activity.getWindow().setBackgroundDrawable(ColorDrawable(
            if (sesameWebEdgeBackground) SesameAppearance.WEB_PAGE_BACKGROUND else DarkPalette.BACKGROUND
        ))
    }

    private fun applyTheme(themed: Context): Boolean = try {
        applyAvailableTheme(themed)
    } catch (_: android.content.res.Resources.NotFoundException) {
        false
    }

    private fun applyAvailableTheme(themed: Context): Boolean {
        if (webAppearance) {
            // WebView はページの初期化時にテーマの isLightTheme 属性を参照する。
            themed.theme.applyStyle(android.R.style.Theme_Material_NoActionBar, true)
            return true
        }
        val theme =
            themed
                .getResources()
                .getIdentifier("ThemeOverlay.AppCompat.Dark", "style", app.packageName)
        if (theme == 0) return false
        themed.getTheme().applyStyle(android.R.style.Theme_Material_NoActionBar, true)
        themed.getTheme().applyStyle(theme, true)
        return true
    }

    fun prepareWebNavigation(view: WebView) {
        if (webAppearance && dark()) {
            if (applyTheme(view.context)) style(view) else stop("unsupported")
        }
    }

    fun activityCreated(activity: Activity) {
        if (stopped) return
        if (app == SupportedApp.SESAME) syncSesameSplashTheme(activity)
        if (ugreen != null &&
            activity.javaClass.compatibleName() == "com.ugreen.iot.connect.ui.SplashActivity"
        ) {
            if (dark()) {
                // ホストは onCreate でスプラッシュ画面終了後のテーマを適用する。
                activity.window.setBackgroundDrawable(ColorDrawable(DarkPalette.BACKGROUND))
                activity.findViewById<View>(android.R.id.content)?.setBackgroundColor(DarkPalette.BACKGROUND)
            }
            post {
                if (!stopped && !activity.isDestroyed) ugreen.syncSplashTheme(activity, dark())
            }
        }
        window(activity.window)
    }

    private fun syncSesameSplashTheme(activity: Activity) {
        val prefs = activity.getSharedPreferences("net.ryuya_dev.darkapps.splash", Context.MODE_PRIVATE)
        val overridden = prefs.getBoolean("overridden", false)
        val useDarkSplash = dark()
        if (useDarkSplash == overridden) return
        val theme = if (useDarkSplash) activity.resources.getIdentifier("SplashDark", "style", app.packageName)
            else if (activity.getSharedPreferences("appearance", Context.MODE_PRIVATE)
                    .getBoolean("dark", false))
                activity.resources.getIdentifier("SplashDark", "style", app.packageName)
            else 0
        if (useDarkSplash && theme == 0) return
        try {
            // Android は次回のコールドスタート前に、ここで保存した起動テーマを読み込む。
            activity.splashScreen.setSplashScreenTheme(theme)
            prefs.edit().putBoolean("overridden", useDarkSplash).apply()
        } catch (_: RuntimeException) {
            // OS がテーマの上書きを拒否してもアプリの起動を続ける。
        }
    }

    fun window(window: Window?) {
        if (!dark() || window == null) return
        if (app == SupportedApp.SESAME)
            window.setBackgroundDrawable(ColorDrawable(
                if (sesameWebEdgeBackground) SesameAppearance.WEB_PAGE_BACKGROUND else DarkPalette.BACKGROUND
            ))
        window.setStatusBarColor(
            if (sesameWebEdgeBackground) SesameAppearance.WEB_PAGE_BACKGROUND else DarkPalette.BACKGROUND
        )
        window.setNavigationBarColor(DarkPalette.BACKGROUND)
        window.setStatusBarContrastEnforced(false)
        window.setNavigationBarContrastEnforced(false)
        val controller = window.getInsetsController()
        if (controller != null)
            controller.setSystemBarsAppearance(
                0,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
            )
        watch(window.getDecorView())
    }

    fun watch(root: View?) {
        if (!dark() || root == null) return
        style(root)
        if (!dark()) return
        val tree = root.viewTreeObserver
        val existing = watched[root]
        if (existing?.tree?.get() === tree && tree.isAlive) return
        if (existing != null) detach(root, existing)
        if (!tree.isAlive) return
        val owner = WeakReference(root)
        val listener = OnGlobalLayoutListener { protectHost { owner.get()?.let(::style) } }
        tree.addOnGlobalLayoutListener(listener)
        watched[root] = Watch(WeakReference(tree), listener)
    }

    private fun detach(root: View, watch: Watch) {
        // 接続前の監視が別のツリーへ移された場合も、現在のツリーから解除する。
        val tree = watch.tree.get()
        if (tree?.isAlive == true) tree.removeOnGlobalLayoutListener(watch.listener)
        val current = root.viewTreeObserver
        if (current !== tree && current.isAlive) current.removeOnGlobalLayoutListener(watch.listener)
    }

    internal fun exportRoots(): Array<WeakReference<View>> =
        watched.snapshotKeys().map { WeakReference(it) }.toTypedArray()

    internal fun retire() {
        darkEnabled = false
        stopped = true
        protectHost { clearWebStyles() }
        protectHost { ugreen?.removeFeedbackStyles() }
        for ((root, watch) in watched.snapshotPairs()) protectHost { detach(root, watch) }
        watched.clear()
    }

    internal fun stop(state: String) {
        if (stopped) return
        retire()
        releaseDrawing()
        report(state)
    }

    internal fun restoreRoots(roots: Array<*>) {
        for (entry in roots) {
            val root = (entry as? WeakReference<*>)?.get() as? View ?: continue
            if (root.isAttachedToWindow) watch(root)
        }
    }

    fun style(view: View?) {
        if (!darkEnabled) return
        if (!guard.allowed()) {
            stop("blocked")
            return
        }
        try {
            guard.arm()
            nativeViews.tree(view)
            failures = 0
        } catch (failure: Throwable) {
            if (failure is VirtualMachineError) throw failure
            if (++failures >= 3) stop("error")
        }
    }

    private fun report(state: String) {
        CrashGuard.submit {
            if (!active()) return@submit
            val data = Bundle()
            data.putString("state", state)
            data.putString("version", version)
            context.contentResolver.call(app.uri()!!, "status", app.packageName, data)
        }
    }
}

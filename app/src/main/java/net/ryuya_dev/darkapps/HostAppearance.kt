package net.ryuya_dev.darkapps

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver.OnGlobalLayoutListener
import android.view.Window
import android.view.WindowInsetsController
import android.webkit.WebView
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

/*
 * One per supported app process. Settings are sampled at launch, avoiding destructive screen
 * recreation.
 */
class HostAppearance(
    context: Context,
    app: SupportedApp,
    observeSesameWebView: (WebView) -> Unit,
) {
    @JvmField val context: Context
    @JvmField val app: SupportedApp
    @JvmField val icons: NeutralIcons = NeutralIcons()
    @JvmField val nativeViews: NativeAppearance
    @JvmField val artwork: DeviceArtwork
    internal val ugreen = if (app == SupportedApp.UGREEN) UgreenAppearance() else null
    private val watched = WeakHashMap<View, OnGlobalLayoutListener>()
    @Volatile private var dark: Boolean = false
    private var failures: Int = 0
    private var version: String? = null
    private var webAppearance = false
    private var sesameWebEdgeBackground = false
    private var guard: CrashGuard? = null

    init {
        this.app = app
        if (app == SupportedApp.POVO) icons.foreground(DarkPalette.ICON)
        nativeViews = NativeAppearance(icons, app, ugreen?.let { it::styleCard }) { view ->
            if (webAppearance) observeSesameWebView(view)
            ugreen?.feedbackAttached(view)
        }
        artwork = DeviceArtwork(app)
        this.context =
            if (context.getApplicationContext() != null) context.getApplicationContext()
            else context
        initializeAppearance(context, app)
    }

    private fun initializeAppearance(context: Context, app: SupportedApp) {
        val packageInfo = context.getPackageManager().getPackageInfo(app.packageName, 0)
        version = packageInfo.versionName
        webAppearance = app.usesWebAppearance(packageInfo.longVersionCode, version) ||
            (app == SupportedApp.SESAME && DexSymbols.provenClass(context.classLoader, SesameBindings.WEB_CLIENT))
        // DexKit で AppAppearance が検出された版または v956 以降の Sesame で WebView 背景色を同期する。
        sesameWebEdgeBackground = app == SupportedApp.SESAME && (
            DexSymbols.provenClass(context.classLoader, SesameBindings.APPEARANCE_STATE) ||
                packageInfo.longVersionCode >= 956L
        )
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
        if (
            app != SupportedApp.UGREEN &&
                !app.accepts(packageInfo.getLongVersionCode(), version) &&
                !DexSymbols.provenTarget(context.classLoader)
        ) {
            report("unsupported")
            return
        }
        guard = CrashGuard(context, reset)
        if (!guard!!.allowed()) {
            report("blocked")
            return
        }
        val night: Boolean =
            ((context.getResources().getConfiguration().uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES)
        dark = ThemeChoice.dark(enabled, mode, night)
        if (dark) {
            guard!!.arm()
            applyTheme(this.context)
        }
        report(if (!enabled) "disabled" else if (dark) "dark" else "light")
    }

    fun dark(): Boolean {
        return dark
    }

    fun prepare(activity: Activity) {
        if (!dark || !activity.javaClass.compatibleName().startsWith(app.activityPrefix)) return
        applyTheme(activity)
        activity.getWindow().setBackgroundDrawable(ColorDrawable(
            if (sesameWebEdgeBackground) SesameAppearance.WEB_PAGE_BACKGROUND else DarkPalette.BACKGROUND
        ))
    }

    private fun applyTheme(themed: Context) {
        if (webAppearance) {
            // WebView reads the theme's isLightTheme attribute when it sets up the page.
            themed.theme.applyStyle(android.R.style.Theme_Material_NoActionBar, true)
            return
        }
        val theme =
            themed
                .getResources()
                .getIdentifier("ThemeOverlay.AppCompat.Dark", "style", app.packageName)
        if (theme == 0) {
            dark = false
            report("unsupported")
            return
        }
        themed.getTheme().applyStyle(android.R.style.Theme_Material_NoActionBar, true)
        themed.getTheme().applyStyle(theme, true)
    }

    fun prepareWebNavigation(view: WebView) {
        if (webAppearance && dark) {
            applyTheme(view.context)
            style(view)
        }
    }

    fun activityCreated(activity: Activity) {
        if (app == SupportedApp.SESAME) syncSesameSplashTheme(activity)
        if (ugreen != null &&
            activity.javaClass.compatibleName() == "com.ugreen.iot.connect.ui.SplashActivity"
        ) {
            if (dark) {
                // The host applies its post-splash theme during onCreate.
                activity.window.setBackgroundDrawable(ColorDrawable(DarkPalette.BACKGROUND))
                activity.findViewById<View>(android.R.id.content)?.setBackgroundColor(DarkPalette.BACKGROUND)
            }
            val useDarkSplash = dark
            activity.window.decorView.post { ugreen.syncSplashTheme(activity, useDarkSplash) }
        }
        window(activity.window)
    }

    private fun syncSesameSplashTheme(activity: Activity) {
        val prefs = activity.getSharedPreferences("net.ryuya_dev.darkapps.splash", Context.MODE_PRIVATE)
        val overridden = prefs.getBoolean("overridden", false)
        if (dark == overridden) return
        val theme = if (dark) activity.resources.getIdentifier("SplashDark", "style", app.packageName)
            else if (activity.getSharedPreferences("appearance", Context.MODE_PRIVATE)
                    .getBoolean("dark", false))
                activity.resources.getIdentifier("SplashDark", "style", app.packageName)
            else 0
        if (dark && theme == 0) return
        try {
            // Android reads this saved launch theme before the next cold start.
            activity.splashScreen.setSplashScreenTheme(theme)
            prefs.edit().putBoolean("overridden", dark).apply()
        } catch (_: RuntimeException) {
            // Keep the app launchable if the platform declines the theme override.
        }
    }

    fun window(window: Window?) {
        if (!dark || window == null) return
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
        if (!dark || root == null) return
        style(root)
        if (watched.containsKey(root)) return
        // Layout events cover navigation, recycled list entries and text updates.
        val owner = WeakReference(root)
        val listener = OnGlobalLayoutListener { owner.get()?.let(::style) }
        root.viewTreeObserver.addOnGlobalLayoutListener(listener)
        watched[root] = listener
    }

    internal fun exportRoots(): Array<WeakReference<View>> =
        watched.keys.map { WeakReference(it) }.toTypedArray()

    internal fun retire() {
        dark = false
        ugreen?.removeFeedbackStyles()
        for ((root, listener) in watched) {
            val tree = root.viewTreeObserver
            if (tree.isAlive) tree.removeOnGlobalLayoutListener(listener)
        }
        watched.clear()
    }

    internal fun restoreRoots(roots: Array<*>) {
        for (entry in roots) {
            val root = (entry as? WeakReference<*>)?.get() as? View ?: continue
            if (root.isAttachedToWindow) watch(root)
        }
    }

    fun style(view: View?) {
        if (!dark) return
        val activeGuard = guard
        if (activeGuard != null && !activeGuard.allowed()) {
            dark = false
            report("blocked")
            return
        }
        try {
            activeGuard?.arm()
            nativeViews.tree(view)
            failures = 0
        } catch (failure: Throwable) {
            if (++failures >= 3) {
                dark = false
                report("error")
            }
        }
    }

    private fun report(state: String?) {
        try {
            val data = Bundle()
            data.putString("state", state)
            data.putString("version", version)
            context.getContentResolver().call(app.uri()!!, "status", app.packageName, data)
        } catch (unavailable: RuntimeException) {
            /* Optional status must never prevent the host from opening. */
        }
    }
}

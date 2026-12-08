package net.ryuya_dev.darkapps

import android.app.Activity
import android.content.Context
import android.content.res.Resources
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.VectorDrawable
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import net.ryuya_dev.darkapps.compat.DexKitConfig
import net.ryuya_dev.darkapps.compat.DexSymbols
import net.ryuya_dev.darkapps.compat.UgreenBindings
import net.ryuya_dev.darkapps.compat.compatibleDeclaredMethod
import net.ryuya_dev.darkapps.compat.compatibleField
import io.github.libxposed.api.XposedInterface.Hooker
import java.lang.reflect.Constructor
import java.lang.reflect.Executable
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.WeakHashMap

/** Color roles specific to UgreenConnect's native screens and React Native device dashboard. */
internal class UgreenAppearance {
    private val tabIcons = ColorMatrixColorFilter(
        floatArrayOf(
            -.76f, 0f, 0f, 0f, 232f,
            0f, -.76f, 0f, 0f, 239f,
            0f, 0f, -.76f, 0f, 241f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )

    private var cards: AccountCard? = null
    private var feedbackType: Class<out WebViewClient>? = null
    private val feedbackViews = WeakHashMap<WebView, Unit>()

    fun installAccountHooks(
        context: Context,
        intercept: (Executable, Hooker) -> Unit,
        unavailable: (String) -> Unit,
    ) {
        val loader = context.classLoader
        val versionCode =
            runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
            }.getOrDefault(-1L)
        val reviewedVersion =
            versionCode in DexKitConfig.KNOWN_VERSIONS[SupportedApp.UGREEN.packageName].orEmpty()
        try {
            val cardType = DexSymbols.findClass(UgreenBindings.CARD_DRAWABLE, loader)
            val fillName =
                DexSymbols.provenBinding(loader, UgreenBindings.CARD_FILL_FIELD)
                    ?: if (reviewedVersion) "e" else null
            val startName =
                DexSymbols.provenBinding(loader, UgreenBindings.CARD_START_FIELD)
                    ?: if (reviewedVersion) "f" else null
            val endName =
                DexSymbols.provenBinding(loader, UgreenBindings.CARD_END_FIELD)
                    ?: if (reviewedVersion) "g" else null
            val dirtyName =
                DexSymbols.provenBinding(loader, UgreenBindings.CARD_SHADER_DIRTY_FIELD)
                    ?: if (reviewedVersion) "k" else null
            if (fillName == null || startName == null || endName == null || dirtyName == null) {
                throw NoSuchFieldException("UCardDrawable のフィールド解決結果が不足しています")
            }
            cards =
                AccountCard(
                    resolveAccountCardContract(
                        type = cardType,
                        fillName = fillName,
                        startName = startName,
                        endName = endName,
                        shaderDirtyName = dirtyName,
                    ),
                )
        } catch (_: ReflectiveOperationException) {
            unavailable("account cards")
        }

        try {
            val client = DexSymbols.findClass(UgreenBindings.FEEDBACK, loader)
                .asSubclass(WebViewClient::class.java)
            val pageFinished = client.getDeclaredMethod(
                "onPageFinished", WebView::class.java, String::class.java,
            )
            check(pageFinished.returnType == Void.TYPE && !Modifier.isStatic(pageFinished.modifiers))
            intercept(pageFinished, Hooker { chain ->
                val result = chain.proceed()
                val view = chain.getArg(0) as? WebView
                if (view != null) applyFeedbackStyle(view)
                result
            })
            feedbackType = client
        } catch (_: ReflectiveOperationException) {
            unavailable("feedback form")
        } catch (_: IllegalStateException) {
            unavailable("feedback form")
        } catch (_: ClassCastException) {
            unavailable("feedback form")
        }
    }

    fun styleCard(drawable: Drawable) {
        cards?.apply(drawable)
    }

    fun feedbackAttached(view: WebView) {
        if (feedbackType?.isInstance(view.webViewClient) == true && !feedbackViews.containsKey(view)) {
            applyFeedbackStyle(view)
        }
    }

    private fun applyFeedbackStyle(view: WebView) {
        if (view.url?.startsWith("https://") != true) return
        feedbackViews[view] = Unit
        view.evaluateJavascript(feedbackStyle, null)
    }

    fun removeFeedbackStyles() {
        for (view in feedbackViews.keys.toList()) {
            view.evaluateJavascript("document.getElementById('dark-app-tools-feedback')?.remove()", null)
        }
        feedbackViews.clear()
    }

    internal data class AccountCardContract(
        val type: Class<*>,
        val fill: Field,
        val start: Field,
        val end: Field,
        val shaderDirty: Field,
    )

    private class AccountCard(private val contract: AccountCardContract) {
        fun apply(drawable: Drawable) {
            if (!contract.type.isInstance(drawable) || contract.fill.getInt(drawable) != 0x99ffffff.toInt()) return
            contract.fill.setInt(drawable, DarkPalette.CARD)
            if (contract.start.getInt(drawable) == Color.WHITE) contract.start.setInt(drawable, 0xff4c5b62.toInt())
            if (contract.end.getInt(drawable) == 0x33ffffff) contract.end.setInt(drawable, 0xff324049.toInt())
            contract.shaderDirty.setBoolean(drawable, true)
            drawable.invalidateSelf()
        }
    }

    internal companion object {
        /** UCardDrawable の型および対象フィールドの契約を厳格に検証する。 */
        internal fun resolveAccountCardContract(
            type: Class<*>,
            fillName: String,
            startName: String,
            endName: String,
            shaderDirtyName: String,
            drawableBase: Class<*> = Drawable::class.java,
        ): AccountCardContract {
            if (!drawableBase.isAssignableFrom(type)) {
                throw NoSuchFieldException("Drawable 継承契約を満たしません: ${type.name}")
            }
            val names = listOf(fillName, startName, endName, shaderDirtyName)
            if (names.distinct().size != names.size) {
                throw NoSuchFieldException("UCardDrawable フィールド名が重複しています")
            }
            fun declaredMutablePublicField(name: String, fieldType: Class<*>): Field =
                type.getDeclaredField(name).also { field ->
                    if (
                        field.type != fieldType ||
                            !Modifier.isPublic(field.modifiers) ||
                            Modifier.isStatic(field.modifiers) ||
                            Modifier.isFinal(field.modifiers)
                    ) {
                        throw NoSuchFieldException("UCardDrawable フィールド契約不一致: $name")
                    }
                }
            return AccountCardContract(
                type = type,
                fill = declaredMutablePublicField(fillName, Int::class.javaPrimitiveType!!),
                start = declaredMutablePublicField(startName, Int::class.javaPrimitiveType!!),
                end = declaredMutablePublicField(endName, Int::class.javaPrimitiveType!!),
                shaderDirty = declaredMutablePublicField(shaderDirtyName, Boolean::class.javaPrimitiveType!!),
            )
        }

        /**
         * BVLinearGradient の setColors(View 派生, ReadableArray) を singleOrNull で厳格探索する。
         * オーバーロード重複やシグネチャ不一致時は null を返して安全にスキップさせる。
         */
        internal fun findLinearGradientSetColors(
            manager: Class<*>,
            readable: Class<*>,
            viewBase: Class<*> = View::class.java,
        ): Method? =
            manager.methods.singleOrNull { method ->
                val parameters = method.parameterTypes
                method.name == "setColors" &&
                    method.returnType == Void.TYPE &&
                    Modifier.isPublic(method.modifiers) &&
                    !Modifier.isStatic(method.modifiers) &&
                    !method.isSynthetic &&
                    !method.isBridge &&
                    parameters.size == 2 &&
                    viewBase.isAssignableFrom(parameters[0]) &&
                    parameters[1] == readable
            }

        /** Compose Color 値クラスの構造契約を検証し、long 引数コンストラクタを返す。 */
        internal fun validateComposeColorConstructor(colorType: Class<*>): Constructor<*> {
            val longType = Long::class.javaPrimitiveType!!
            if (!colorType.name.startsWith("androidx.compose.ui.graphics.")) {
                throw ClassNotFoundException("Compose Color パッケージ契約不一致: ${colorType.name}")
            }
            val instanceLongFields =
                colorType.declaredFields.count {
                    !Modifier.isStatic(it.modifiers) && it.type == longType
                }
            if (instanceLongFields != 1) {
                throw NoSuchFieldException("Compose Color 値クラス契約不一致: ${colorType.name}")
            }
            return colorType.getDeclaredConstructor(longType).apply { isAccessible = true }
        }

        /** Compose Color.Unspecified の静的フィールド契約とパック値（非 sRGB ゼロチャネル）を検証する。 */
        internal fun resolveUnspecifiedColorValue(colorType: Class<*>, field: Field): Long {
            val longType = Long::class.javaPrimitiveType!!
            if (field.declaringClass != colorType || field.type != longType || !Modifier.isStatic(field.modifiers)) {
                throw NoSuchFieldException("Compose Color.Unspecified フィールド契約不一致: ${field.name}")
            }
            val packed = field.getLong(null)
            // Compose の Unspecified は色空間 ID が非ゼロかつ上位 32bit (ARGB) が 0 である。
            if (packed == 0L || (packed ushr 32) != 0L) {
                throw IllegalStateException("Compose Color.Unspecified 値契約不一致: $packed")
            }
            return packed
        }

        val feedbackStyle = """
            (() => {
              if (document.getElementById('dark-app-tools-feedback')) return;
              const style = document.createElement('style');
              style.id = 'dark-app-tools-feedback';
              style.textContent = `
                :is(button:disabled, uni-button[disabled], [role="button"][aria-disabled="true"],
                    .u-button--disabled) {
                  background-color: #283438 !important;
                  color: #adb9c0 !important;
                }
                :is(button:disabled, uni-button[disabled], [role="button"][aria-disabled="true"],
                    .u-button--disabled) :is(span, uni-text) {
                  color: inherit !important;
                }
                :is(input, textarea)::placeholder { color: #aab5bb !important; }
              `;
              document.head?.appendChild(style);
            })();
        """.trimIndent()
    }

    fun syncSplashTheme(activity: Activity, dark: Boolean) {
        val prefs = activity.getSharedPreferences("net.ryuya_dev.darkapps.splash", Context.MODE_PRIVATE)
        val applied = prefs.getBoolean("overridden", false)
        if (dark == applied) return
        val theme = if (dark) {
            activity.resources.getIdentifier("Theme.Material3.Dark.NoActionBar", "style", activity.packageName)
        } else {
            Resources.ID_NULL
        }
        if (dark && theme == Resources.ID_NULL) return
        try {
            // Android draws this preview before the app process starts and reads it on the next launch.
            activity.splashScreen.setSplashScreenTheme(theme)
            prefs.edit().putBoolean("overridden", dark).apply()
        } catch (_: RuntimeException) {
            // The in-app appearance still works when Android cannot save a starting theme.
        }
    }

    fun drawable(resources: Resources, id: Int, original: Drawable?): Drawable? {
        if (id ushr 24 != 0x7f || original == null) return original
        val name = try {
            resources.getResourceEntryName(id)
        } catch (_: Resources.NotFoundException) {
            return original
        }
        return when (name) {
            "bg_app_page" -> GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(DashboardPalette.TOP, DarkPalette.BACKGROUND),
            )
            "uikit_segmented_tab_selected_pill" ->
                if (original is GradientDrawable) {
                    (original.mutate() as GradientDrawable).apply { setColor(DarkPalette.CARD) }
                } else original
            "list_check_2", "slideshow_view" ->
                if (original is VectorDrawable) original.mutate().apply { setTint(DarkPalette.TEXT) }
                else original
            "tab_devices", "tab_devices_select", "tab_mine", "tab_mine_select",
            "tab_events", "tab_events_select" ->
                if (original is VectorDrawable) original.mutate().apply { colorFilter = tabIcons }
                else original
            else -> original
        }
    }

    fun installReactHooks(
        loader: ClassLoader,
        intercept: (Executable, Hooker) -> Unit,
        unavailable: (String) -> Unit,
    ) {
        val intType = Int::class.javaPrimitiveType!!
        try {
            val background = DexSymbols.findClass(
                "com.facebook.react.uimanager.BackgroundStyleApplicator", loader,
            )
            intercept(background.getDeclaredMethod("setBackgroundColor", View::class.java, Int::class.javaObjectType),
                Hooker { chain ->
                    val color = chain.getArg(1) as? Int ?: return@Hooker chain.proceed()
                    val mapped = DashboardPalette.surface(color)
                    if (mapped == color) chain.proceed()
                    else chain.proceed(arrayOf(chain.getArg(0), mapped))
                },
            )
        } catch (_: ReflectiveOperationException) {
            unavailable("background")
        }

        try {
            val span = DexSymbols.findClass(
                "com.facebook.react.views.text.internal.span.ReactForegroundColorSpan", loader,
            )
            intercept(span.getDeclaredConstructor(intType), Hooker { chain ->
                val color = chain.getArg(0) as Int
                val mapped = DarkPalette.foreground(color)
                if (mapped == color) chain.proceed() else chain.proceed(arrayOf(mapped))
            })
        } catch (_: ReflectiveOperationException) {
            unavailable("text")
        }

        // BVLinearGradient は独自シェーダーを使うため View 背景としては色を取得できない。
        try {
            val manager = DexSymbols.findClass("com.BV.LinearGradient.LinearGradientManager", loader)
            val readable = DexSymbols.findClass("com.facebook.react.bridge.ReadableArray", loader)
            val javaArray = DexSymbols.findClass("com.facebook.react.bridge.JavaOnlyArray", loader)
            val setter =
                findLinearGradientSetColors(manager, readable)
                    ?: throw NoSuchMethodException("BVLinearGradient.setColors")
            val entries = readable.getMethod("toArrayList")
            val create = javaArray.getConstructor()
            val append = javaArray.getMethod("pushInt", intType)
            intercept(setter, Hooker { chain ->
                val palette = chain.getArg(1) ?: return@Hooker chain.proceed()
                val stops = entries.invoke(palette) as? List<*> ?: return@Hooker chain.proceed()
                val mapped = DashboardPalette.gradient(stops) ?: return@Hooker chain.proceed()
                val replacement = create.newInstance()
                for (color in mapped) append.invoke(replacement, color)
                chain.proceed(arrayOf(chain.getArg(0), replacement))
            })
        } catch (_: ReflectiveOperationException) {
            unavailable("gradient")
        }
        installDashboardIcons(loader, intercept, unavailable)
    }

    private fun installDashboardIcons(
        loader: ClassLoader,
        intercept: (Executable, Hooker) -> Unit,
        unavailable: (String) -> Unit,
    ) {
        try {
            val renderable = DexSymbols.findClass("com.horcrux.svg.RenderableView", loader)
            val virtualView = DexSymbols.findClass("com.horcrux.svg.VirtualView", loader)
            val readable = DexSymbols.findClass("com.facebook.react.bridge.ReadableArray", loader)
            val svgView = virtualView.getDeclaredMethod("getSvgView").apply { isAccessible = true }
            val setup = renderable.getDeclaredMethod(
                "setupPaint", Paint::class.java, Float::class.javaPrimitiveType, readable,
            )
            intercept(setup, Hooker { chain ->
                val result = chain.proceed()
                val paint = chain.getArg(0) as Paint
                val color = paint.color
                if (paint.shader == null && Color.alpha(color) != 0 &&
                    Color.blue(color) < 115 && DarkPalette.neutral(color)
                ) {
                    val svg = svgView.invoke(chain.getThisObject()) as? View
                    if (svg != null) {
                        val limit = 48 * svg.resources.displayMetrics.density
                        if (svg.width in 1..limit.toInt() && svg.height in 1..limit.toInt()) {
                            paint.color = DarkPalette.foreground(color)
                        }
                    }
                }
                result
            })
        } catch (_: ReflectiveOperationException) {
            unavailable("dashboard icons")
        }
    }

    fun installProfileHooks(
        context: Context,
        intercept: (Executable, Hooker) -> Unit,
        unavailable: (String) -> Unit,
    ) {
        // The account menu is composed with its own fixed light brush and explicit color roles.
        try {
            val loader = context.classLoader
            fun hostClass(name: String) = DexSymbols.findClass(name, loader)
            val screen = hostClass("com.ugreen.iot.connect.ui.screen.MineScreen")
            val composer = hostClass(UgreenBindings.COMPOSER)
            val longType = Long::class.javaPrimitiveType!!
            val intType = Int::class.javaPrimitiveType!!
            val getColor = hostClass(UgreenBindings.COLOR_RESOURCES).compatibleDeclaredMethod("t", composer, intType)
            check(getColor.returnType == longType && Modifier.isStatic(getColor.modifiers))
            val content = screen.declaredMethods.filter { method ->
                method.returnType == Void.TYPE && !Modifier.isStatic(method.modifiers) && !method.isSynthetic &&
                    method.parameterTypes.takeLast(2) == listOf(composer, intType)
            }
            check(content.isNotEmpty())
            val roles = mapOf(
                "color_font_primary" to DarkPalette.TEXT,
                "color_font_weak" to DarkPalette.SECONDARY,
                "color_line_weak" to DarkPalette.CARD_OUTLINE,
                "color_card_bg_solid_secondary" to DarkPalette.CARD,
                "color_card_bg_opacity" to 0x3329363b,
            ).mapKeys { (name, _) -> context.resources.getIdentifier(name, "color", context.packageName) }
                .filterKeys { it != 0 }
            val composing = ThreadLocal<Boolean>()
            for (method in content) {
                intercept(method, Hooker { chain ->
                    val previous = composing.get()
                    composing.set(true)
                    try {
                        chain.proceed()
                    } finally {
                        if (previous == null) composing.remove() else composing.set(previous)
                    }
                })
            }
            intercept(getColor, Hooker { chain ->
                val replacement = if (composing.get() == true) roles[chain.getArg(1) as Int] else null
                if (replacement == null) chain.proceed() else composeColor(replacement)
            })
            installProfileBrush(loader, composing, intercept, unavailable)
            installProfileIcons(loader, composer, composing, intercept, unavailable)
        } catch (_: ReflectiveOperationException) {
            unavailable("account profile")
        } catch (_: IllegalStateException) {
            unavailable("account profile")
        }
    }

    private fun installProfileBrush(
        loader: ClassLoader,
        composing: ThreadLocal<Boolean>,
        intercept: (Executable, Hooker) -> Unit,
        unavailable: (String) -> Unit,
    ) {
        try {
            val longType = Long::class.javaPrimitiveType!!
            val background = DexSymbols.findClass("androidx.compose.foundation.BackgroundKt", loader)
                .declaredMethods.singleOrNull { method ->
                    val parameters = method.parameterTypes
                    Modifier.isStatic(method.modifiers) && parameters.size == 3 &&
                        method.returnType == parameters[0] && parameters[0].isInterface &&
                        parameters[0].name.startsWith("androidx.compose.ui.") &&
                        parameters[1].name.startsWith("androidx.compose.ui.graphics.") &&
                        parameters[1].constructors.any { constructor ->
                            constructor.parameterTypes.toList() ==
                                listOf(List::class.java, ArrayList::class.java, longType, longType)
                        } && !parameters[2].isPrimitive
                } ?: throw NoSuchMethodException("Compose brush background")
            val color = DexSymbols.findClass(UgreenBindings.COMPOSE_COLOR, loader)
            val colorValue = validateComposeColorConstructor(color)
            val profileBrush = background.parameterTypes[1]
                .getConstructor(List::class.java, ArrayList::class.java, longType, longType)
                .newInstance(
                    listOf(
                        colorValue.newInstance(composeColor(DashboardPalette.TOP)),
                        colorValue.newInstance(composeColor(DarkPalette.CARD)),
                    ),
                    null, 0L, Float.POSITIVE_INFINITY.toRawBits().toLong(),
                )
            intercept(background, Hooker { chain ->
                if (composing.get() != true) chain.proceed()
                else chain.proceed(arrayOf(chain.getArg(0), profileBrush, chain.getArg(2)))
            })
        } catch (_: ReflectiveOperationException) {
            unavailable("account profile gradient")
        } catch (_: IllegalStateException) {
            unavailable("account profile gradient")
        }
    }

    private fun installProfileIcons(
        loader: ClassLoader,
        composer: Class<*>,
        composing: ThreadLocal<Boolean>,
        intercept: (Executable, Hooker) -> Unit,
        unavailable: (String) -> Unit,
    ) {
        try {
            val longType = Long::class.javaPrimitiveType!!
            val intType = Int::class.javaPrimitiveType!!
            val iconTint = DexSymbols.findClass("androidx.compose.material3.IconKt", loader)
                .declaredMethods.filter { method ->
                    val parameters = method.parameterTypes
                    method.returnType == Void.TYPE && Modifier.isStatic(method.modifiers) &&
                        parameters.size == 7 && parameters[1] == String::class.java &&
                        parameters[2].isInterface && parameters[2].name.startsWith("androidx.compose.ui.") &&
                        parameters.takeLast(4) == listOf(longType, composer, intType, intType)
                }
            if (iconTint.isEmpty()) throw NoSuchMethodException("Compose icon tint")
            val color = DexSymbols.findClass(UgreenBindings.COMPOSE_COLOR, loader)
            validateComposeColorConstructor(color)
            val unspecifiedColor =
                resolveUnspecifiedColorValue(color, color.compatibleField("g"))
            for (method in iconTint) {
                intercept(method, Hooker { chain ->
                    if (composing.get() != true) return@Hooker chain.proceed()
                    val packed = chain.getArg(3) as Long
                    val original = (packed ushr 32).toInt()
                    val mapped = when {
                        packed == unspecifiedColor -> DarkPalette.TEXT
                        packed.toInt() == 0 -> DarkPalette.foreground(original)
                        else -> original
                    }
                    if (packed != unspecifiedColor && mapped == original) return@Hooker chain.proceed()
                    val args = Array<Any?>(method.parameterCount, chain::getArg)
                    args[3] = composeColor(mapped)
                    chain.proceed(args)
                })
            }
        } catch (_: ReflectiveOperationException) {
            unavailable("account profile icons")
        } catch (_: IllegalStateException) {
            unavailable("account profile icons")
        }
    }

    private fun composeColor(argb: Int) = argb.toLong() shl 32

    private object DashboardPalette {
        val TOP = 0xff1b302c.toInt()

        fun surface(color: Int): Int {
            if (!pale(color) || Color.alpha(color) == 0) return color
            val mapped = if (minChannel(color) >= 246) DarkPalette.SURFACE else DarkPalette.CARD
            return withAlpha(color, mapped)
        }

        fun gradient(stops: List<*>): IntArray? {
            if (stops.size < 2) return null
            val mapped = IntArray(stops.size)
            var changed = false
            for ((index, stop) in stops.withIndex()) {
                val color = (stop as? Number)?.toInt() ?: return null
                if (Color.alpha(color) != 0 && !pale(color)) return null
                val target = if (Color.red(color) + 10 < Color.green(color)) TOP else DarkPalette.BACKGROUND
                mapped[index] = withAlpha(color, target)
                changed = changed || mapped[index] != color
            }
            return mapped.takeIf { changed }
        }

        private fun pale(color: Int): Boolean {
            val low = minChannel(color)
            val high = maxOf(Color.red(color), Color.green(color), Color.blue(color))
            return low >= 205 && high - low <= 45
        }

        private fun minChannel(color: Int) =
            minOf(Color.red(color), Color.green(color), Color.blue(color))

        private fun withAlpha(original: Int, replacement: Int) =
            (original and 0xff000000.toInt()) or (replacement and 0x00ffffff)
    }
}

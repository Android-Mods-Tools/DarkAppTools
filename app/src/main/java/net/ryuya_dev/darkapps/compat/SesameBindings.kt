package net.ryuya_dev.darkapps.compat

import net.ryuya_dev.darkapps.SesameWebAppearance
import android.util.Log
import java.io.File
import java.lang.reflect.Modifier
import org.luckypray.dexkit.DexKitBridge

internal object SesameBindings {
    const val WEB_CLIENT = "sesame.web.client"
    const val APPEARANCE_STATE = "sesame.appearance.state"
    const val APPEARANCE_APPLY = "M:co.candyhouse.app.SesameActivity#appearance(appearance)"
    private const val WEB_VIEW = "android.webkit.WebView"
    private const val CLIENT = "android.webkit.WebViewClient"

    /** 単一 APK を対象に Sesame WebView / 外観シンボルを探索する。 */
    fun exploreWeb(apk: File): Map<String, String>? = exploreWeb(listOf(apk))

    /** base APK と split APK 群を対象に Sesame WebView / 外観シンボルを探索する。 */
    fun exploreWeb(apks: List<File>): Map<String, String>? {
        return DexKitNative.withBridge(apks) { bridge ->
            val home = bridge.findClass {
                matcher {
                    usingStrings(listOf(SesameWebAppearance.ORIGIN, "/?appHome=1&fromType=app"))
                }
            }.singleOrNull { it.name.startsWith("co.candyhouse.app.") } ?: return@withBridge null
            val clients = home.methods.asSequence().filter { method ->
                val calls = method.invokes
                calls.any {
                    it.declaredClassName == WEB_VIEW && it.name == "loadUrl" &&
                        it.paramTypeNames == listOf("java.lang.String") && it.returnTypeName == "void"
                } && calls.any {
                    it.declaredClassName == WEB_VIEW && it.name == "setWebViewClient" &&
                        it.paramTypeNames == listOf(CLIENT) && it.returnTypeName == "void"
                }
            }.flatMap { it.invokes.asSequence() }.filter { it.name == "<init>" }
                .mapNotNull { it.declaredClass }
                .filter { it.superClass?.name == CLIENT }
                .distinctBy { it.name }
                .filter { client ->
                    client.methods.singleOrNull {
                        it.name == "onPageFinished" && it.paramTypeNames == listOf(WEB_VIEW, "java.lang.String") &&
                            it.returnTypeName == "void" && Modifier.isPublic(it.modifiers) && !Modifier.isStatic(it.modifiers)
                    } != null
                }.toList()
            val client = clients.singleOrNull() ?: return@withBridge null
            val result = linkedMapOf("C:$WEB_CLIENT" to client.name)
            // Newer Sesame builds apply their own light system-bar flags after onCreate.
            // Identify the appearance value from its semantic string, then verify the
            // activity has exactly one public appearance application accepting it. The
            // method queries the decor view before applying system-bar appearance flags.
            val states = bridge.findClass {
                matcher { usingStrings("AppAppearance(dark=") }
            }
            val state = states.singleOrNull()
            val setters = if (state == null) emptyList() else home.methods.filter { method ->
                    method.paramTypeNames == listOf(state.name) &&
                        method.returnTypeName == "void" &&
                        Modifier.isPublic(method.modifiers) &&
                        !Modifier.isStatic(method.modifiers) &&
                        method.invokes.any { it.declaredClassName == "android.view.Window" &&
                            it.name == "getDecorView" }
                }
            Log.i("DarkAppTools", "Sesame DexKit appearance candidates=" + states.size +
                " barWriters=" + setters.size + " home=" + home.name)
            if (state != null && setters.size == 1) {
                result["C:$APPEARANCE_STATE"] = state.name
                result[APPEARANCE_APPLY] = setters.single().name
            }
            result
        }
    }
}

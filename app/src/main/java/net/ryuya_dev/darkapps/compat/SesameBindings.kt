package net.ryuya_dev.darkapps.compat

import net.ryuya_dev.darkapps.SesameWebAppearance
import android.util.Log
import java.io.File
import java.lang.reflect.Modifier
import org.luckypray.dexkit.DexKitBridge

internal object SesameBindings {
    const val WEB_CLIENT = "sesame.web.client"
    const val APPEARANCE_STATE = "sesame.appearance.state"
    private const val WEB_VIEW = "android.webkit.WebView"
    private const val CLIENT = "android.webkit.WebViewClient"

    fun exploreWeb(apk: File): Map<String, String>? {
        System.loadLibrary("dexkit")
        return DexKitBridge.create(apk.path).use { bridge ->
            bridge.setThreadNum(2)
            val home = bridge.findClass {
                matcher {
                    usingStrings(listOf(SesameWebAppearance.ORIGIN, "/?appHome=1&fromType=app"))
                }
            }.singleOrNull { it.name.startsWith("co.candyhouse.app.") } ?: return@use null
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
            val client = clients.singleOrNull() ?: return@use null
            val result = linkedMapOf("C:$WEB_CLIENT" to client.name)
            // Newer Sesame builds apply their own light system-bar flags after onCreate.
            // Identify the appearance value from its semantic string, then verify the
            // activity has exactly one public setter accepting it. No obfuscated name is kept.
            val states = bridge.findClass {
                matcher { usingStrings("AppAppearance(dark=") }
            }
            val state = states.singleOrNull()
            val setters = if (state == null) 0 else home.methods.count { method ->
                    method.paramTypeNames == listOf(state.name) &&
                        method.returnTypeName == "void" &&
                        Modifier.isPublic(method.modifiers) &&
                        !Modifier.isStatic(method.modifiers)
                }
            Log.i("DarkAppTools", "Sesame DexKit appearance candidates=" + states.size +
                " setters=" + setters + " home=" + home.name)
            if (state != null && setters == 1) result["C:$APPEARANCE_STATE"] = state.name
            result
        }
    }
}

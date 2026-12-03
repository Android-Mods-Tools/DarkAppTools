package net.ryuya_dev.darkapps.compat

import java.io.File
import java.lang.reflect.Modifier
import org.luckypray.dexkit.DexKitBridge

internal object UgreenBindings {
    const val FEEDBACK = "com.ugreen.iot.connect.ui.user.g0"
    const val COLOR_RESOURCES = "ag.b"
    const val COMPOSER = "androidx.compose.runtime.i"
    private const val FEEDBACK_ACTIVITY = "com.ugreen.iot.connect.ui.user.FeedbackWebViewActivity"
    private const val MINE = "com.ugreen.iot.connect.ui.screen.MineScreen"
    private const val WEB_VIEW = "android.webkit.WebView"
    private const val WEB_CLIENT = "android.webkit.WebViewClient"
    val classes = listOf(FEEDBACK, COLOR_RESOURCES, COMPOSER)

    fun explore(apk: File): Map<String, String?> {
        System.loadLibrary("dexkit")
        return DexKitBridge.create(apk.path).use { bridge ->
            bridge.setThreadNum(2)
            val bindings = classes.associate { "C:$it" to null }.toMutableMap<String, String?>()
            val colorKey = "M:$COLOR_RESOURCES#t($COMPOSER,int)"
            bindings[colorKey] = null
            bindings["C:$FEEDBACK"] = feedbackClient(bridge)
            val screen = bridge.getClassData(MINE) ?: return@use bindings
            val composers = screen.methods.filter { method ->
                method.returnTypeName == "void" && !Modifier.isStatic(method.modifiers) &&
                    method.paramTypeNames.lastOrNull() == "int"
            }.mapNotNull { it.paramTypeNames.dropLast(1).lastOrNull() }
                .filter { it.startsWith("androidx.compose.runtime.") }
                .toSet()
            val color = screen.methods.flatMap { it.invokes }.distinctBy { it.descriptor }.singleOrNull { method ->
                val params = method.paramTypeNames
                method.returnTypeName == "long" && params.size == 2 && params[1] == "int" &&
                    params[0] in composers &&
                    Modifier.isPublic(method.modifiers) && Modifier.isStatic(method.modifiers) &&
                    method.invokes.any {
                        it.declaredClassName == "android.content.res.Resources" && it.name == "getColor" &&
                            it.paramTypeNames == listOf("int", "android.content.res.Resources\$Theme") &&
                            it.returnTypeName == "int"
                    }
            } ?: return@use bindings
            bindings["C:$COLOR_RESOURCES"] = color.declaredClassName
            bindings["C:$COMPOSER"] = color.paramTypeNames[0]
            bindings[colorKey] = color.name
            bindings
        }
    }

    private fun feedbackClient(bridge: DexKitBridge): String? {
        val activity = bridge.getClassData(FEEDBACK_ACTIVITY) ?: return null
        val constructors = activity.methods.filter { method ->
            method.invokes.any {
                it.declaredClassName == WEB_VIEW && it.name == "setWebViewClient" &&
                    it.paramTypeNames == listOf(WEB_CLIENT) && it.returnTypeName == "void"
            }
        }.flatMap { it.invokes }.filter {
            it.name == "<init>" && it.paramTypeNames == listOf(FEEDBACK_ACTIVITY)
        }.mapNotNull { it.declaredClass }.distinctBy { it.name }
        val client = constructors.singleOrNull { type ->
            type.superClass?.name == WEB_CLIENT && type.methods.any {
                it.name == "doUpdateVisitedHistory" && it.returnTypeName == "void" &&
                    it.paramTypeNames == listOf(WEB_VIEW, "java.lang.String", "boolean") &&
                    "feedback-h5/feedback" in it.usingStrings
            } && type.methods.singleOrNull {
                it.name == "onPageFinished" && it.returnTypeName == "void" &&
                    it.paramTypeNames == listOf(WEB_VIEW, "java.lang.String") &&
                    Modifier.isPublic(it.modifiers) && !Modifier.isStatic(it.modifiers) &&
                    it.usingFields.any { use -> use.field.typeName == FEEDBACK_ACTIVITY }
            } != null
        } ?: return null
        return client.name
    }
}

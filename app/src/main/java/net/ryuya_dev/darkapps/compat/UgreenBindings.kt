package net.ryuya_dev.darkapps.compat

import java.io.File
import java.lang.reflect.Modifier
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.FieldUsingType

/**
 * UgreenConnect 向けの難読化クラス・メソッド・フィールドを DexKit で意味的に解決する。
 */
internal object UgreenBindings {
    const val FEEDBACK = "com.ugreen.iot.connect.ui.user.g0"
    const val COLOR_RESOURCES = "ag.b"
    const val COMPOSER = "androidx.compose.runtime.i"
    const val COMPOSE_COLOR = "androidx.compose.ui.graphics.z"
    const val COMPOSE_COLOR_UNSPECIFIED = "F:$COMPOSE_COLOR#g"
    const val CARD_DRAWABLE = "com.ugreen.uikit.drawable.UCardDrawable"
    const val CARD_FILL_FIELD = "F:$CARD_DRAWABLE#e"
    const val CARD_START_FIELD = "F:$CARD_DRAWABLE#f"
    const val CARD_END_FIELD = "F:$CARD_DRAWABLE#g"
    const val CARD_SHADER_DIRTY_FIELD = "F:$CARD_DRAWABLE#k"

    private const val FEEDBACK_ACTIVITY = "com.ugreen.iot.connect.ui.user.FeedbackWebViewActivity"
    private const val MINE = "com.ugreen.iot.connect.ui.screen.MineScreen"
    private const val ICON_KT = "androidx.compose.material3.IconKt"
    private const val WEB_VIEW = "android.webkit.WebView"
    private const val WEB_CLIENT = "android.webkit.WebViewClient"
    private const val DRAWABLE = "android.graphics.drawable.Drawable"

    val classes = listOf(FEEDBACK, COLOR_RESOURCES, COMPOSER, COMPOSE_COLOR, CARD_DRAWABLE)

    /** 単一 APK を対象に UGREEN 向けシンボルを探索する。 */
    fun explore(apk: File): Map<String, String?> = explore(listOf(apk))

    /** base APK と split APK 群を対象に UGREEN 向けシンボルを探索する。 */
    fun explore(apks: List<File>): Map<String, String?> {
        return DexKitNative.withBridge(apks) { bridge ->
            val bindings = classes.associate { "C:$it" to null }.toMutableMap<String, String?>()
            val colorKey = "M:$COLOR_RESOURCES#t($COMPOSER,int)"
            bindings[colorKey] = null
            bindings[COMPOSE_COLOR_UNSPECIFIED] = null
            bindings["C:$FEEDBACK"] = feedbackClient(bridge)
            bindCardDrawable(bridge, bindings)

            val screen = bridge.getClassData(MINE)
            if (screen != null) {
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
                }
                if (color != null) {
                    bindings["C:$COLOR_RESOURCES"] = color.declaredClassName
                    bindings["C:$COMPOSER"] = color.paramTypeNames[0]
                    bindings[colorKey] = color.name
                }
            }
            bindComposeColor(bridge, bindings["C:$COMPOSER"], bindings)
            bindings
        }
    }

    /**
     * Compose の Color 値クラスと Color.Unspecified 静的フィールドを IconKt 経由で意味的に解決する。
     */
    private fun bindComposeColor(
        bridge: DexKitBridge,
        composerName: String?,
        bindings: MutableMap<String, String?>,
    ) {
        val iconKt = bridge.getClassData(ICON_KT)
        if (iconKt != null && composerName != null) {
            val iconMethods = iconKt.methods.filter { method ->
                val params = method.paramTypeNames
                method.returnTypeName == "void" &&
                    Modifier.isStatic(method.modifiers) &&
                    params.size == 7 &&
                    params[1] == "java.lang.String" &&
                    params[2].startsWith("androidx.compose.ui.") &&
                    params.takeLast(4) == listOf("long", composerName, "int", "int")
            }
            val unspecifiedField =
                iconMethods
                    .flatMap { it.usingFields }
                    .filter { it.usingType == FieldUsingType.Read }
                    .map { it.field }
                    .distinctBy { it.descriptor }
                    .singleOrNull { field ->
                        field.typeName == "long" &&
                            Modifier.isStatic(field.modifiers) &&
                            field.declaredClassName.startsWith("androidx.compose.ui.graphics.") &&
                            isComposeColorClass(field.declaredClass)
                    }
            if (unspecifiedField != null) {
                bindings["C:$COMPOSE_COLOR"] = unspecifiedField.declaredClassName
                bindings[COMPOSE_COLOR_UNSPECIFIED] = unspecifiedField.name
                return
            }
        }
        // IconKt から一意解決できない場合でも、Color クラス本体のみを文字列アンカーと値クラス構造から特定する。
        val colorClass =
            bridge.findClass {
                searchPackages("androidx.compose.ui.graphics")
                matcher { usingStrings(listOf("Color(")) }
            }.singleOrNull(::isComposeColorClass)
        if (colorClass != null) {
            bindings["C:$COMPOSE_COLOR"] = colorClass.name
        }
    }

    private fun isComposeColorClass(type: org.luckypray.dexkit.result.ClassData?): Boolean {
        if (type == null || !type.name.startsWith("androidx.compose.ui.graphics.")) return false
        val hasLongConstructor =
            type.methods.any { it.name == "<init>" && it.paramTypeNames == listOf("long") }
        val instanceLongFields =
            type.fields.count { !Modifier.isStatic(it.modifiers) && it.typeName == "long" }
        return hasLongConstructor && instanceLongFields == 1
    }

    /** 塗りつぶし、グラデーション始点、終点の順で読み書きが一致した組だけを採用する。 */
    internal fun cardColors(reads: List<String>, writes: List<String>): Map<String, String> {
        if (reads.size != 3 || reads.distinct().size != 3 || reads != writes) return emptyMap()
        return mapOf(CARD_FILL_FIELD to reads[0], CARD_START_FIELD to reads[1], CARD_END_FIELD to reads[2])
    }

    /** UCardDrawable の継承契約と一意に特定できるシェーダー更新フラグを検証・記録する。 */
    private fun bindCardDrawable(
        bridge: DexKitBridge,
        bindings: MutableMap<String, String?>,
    ) {
        for (key in listOf(CARD_FILL_FIELD, CARD_START_FIELD, CARD_END_FIELD, CARD_SHADER_DIRTY_FIELD))
            bindings[key] = null
        val card = bridge.getClassData(CARD_DRAWABLE) ?: return
        if (card.superClass?.name != DRAWABLE) return
        bindings["C:$CARD_DRAWABLE"] = card.name
        val drawMethod =
            card.methods.singleOrNull {
                it.name == "draw" &&
                    it.returnTypeName == "void" &&
                    it.paramTypeNames == listOf("android.graphics.Canvas") &&
                    !Modifier.isStatic(it.modifiers)
            }
        val boundsMethod =
            card.methods.singleOrNull {
                it.name == "onBoundsChange" &&
                    it.returnTypeName == "void" &&
                    it.paramTypeNames == listOf("android.graphics.Rect") &&
                    !Modifier.isStatic(it.modifiers)
            }
        if (drawMethod != null && boundsMethod != null) {
            val readInDraw =
                drawMethod.usingFields
                    .filter { it.usingType == FieldUsingType.Read && it.field.declaredClassName == card.name }
                    .map { it.field.descriptor }
                    .toSet()
            val dirtyField =
                boundsMethod.usingFields
                    .filter { it.usingType == FieldUsingType.Write && it.field.declaredClassName == card.name }
                    .map { it.field }
                    .distinctBy { it.descriptor }
                    .singleOrNull { field ->
                        field.typeName == "boolean" &&
                            Modifier.isPublic(field.modifiers) &&
                            !Modifier.isStatic(field.modifiers) &&
                            !Modifier.isFinal(field.modifiers) &&
                            field.descriptor in readInDraw
                    }
            if (dirtyField != null) {
                bindings[CARD_SHADER_DIRTY_FIELD] = dirtyField.name
                val inflate = card.methods.singleOrNull {
                    it.name == "inflate" && !Modifier.isStatic(it.modifiers) && it.returnTypeName == "void" &&
                        it.paramTypeNames == listOf(
                            "android.content.res.Resources", "org.xmlpull.v1.XmlPullParser",
                            "android.util.AttributeSet", "android.content.res.Resources\$Theme",
                        )
                } ?: return
                // 宣言順や難読化名に依存せず、色の取得と描画の双方で照合する。透明度用の整数は除外する。
                if (inflate.invokes.none {
                        it.declaredClassName == "android.content.res.TypedArray" && it.name == "getColor" &&
                            it.paramTypeNames == listOf("int", "int") && it.returnTypeName == "int"
                    }) return
                val calls = drawMethod.invokes
                val paint = calls.indexOfFirst {
                    it.declaredClassName == "android.graphics.Paint" && it.name == "setColor" &&
                        it.paramTypeNames == listOf("int")
                }
                val gradient = calls.indexOfFirst {
                    it.declaredClassName == "android.graphics.LinearGradient" && it.name == "<init>" &&
                        it.paramTypeNames == listOf("float", "float", "float", "float", "int", "int",
                            "android.graphics.Shader\$TileMode")
                }
                if (paint < 0 || gradient <= paint) return
                val alpha = card.methods.filter { it.name == "getAlpha" || it.name == "setAlpha" }
                    .flatMap { it.usingFields }.map { it.field.descriptor }.toSet()
                fun colors(method: org.luckypray.dexkit.result.MethodData, usage: FieldUsingType) =
                    method.usingFields.filter { it.usingType == usage }.map { it.field }.filter {
                        it.declaredClassName == card.name && it.typeName == "int" &&
                            Modifier.isPublic(it.modifiers) && !Modifier.isStatic(it.modifiers) &&
                            !Modifier.isFinal(it.modifiers) && it.descriptor !in alpha
                    }.map { it.name }
                bindings.putAll(cardColors(colors(drawMethod, FieldUsingType.Read), colors(inflate, FieldUsingType.Write)))
            }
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

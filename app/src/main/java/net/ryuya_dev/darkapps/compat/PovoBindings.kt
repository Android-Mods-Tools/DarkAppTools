package net.ryuya_dev.darkapps.compat

import java.io.File
import java.lang.reflect.Modifier
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.FieldUsingType
import org.luckypray.dexkit.result.MethodData

/** The drawable fill and RecyclerView contracts consumed by the povo view styling hooks. */
internal object PovoBindings {
    const val SHAPE = "Md.g"
    const val STATE = "Md.g\$b"
    const val ADAPTER = "androidx.recyclerview.widget.RecyclerView\$Adapter"
    const val CARD = "androidx.cardview.widget.CardView"
    private const val COLOR_LIST = "android.content.res.ColorStateList"
    private const val CONSTANT_STATE = "android.graphics.drawable.Drawable\$ConstantState"
    val classes = listOf(SHAPE, STATE, ADAPTER, CARD)

    /** 単一 APK を対象に povo 向けシンボルを探索する。 */
    fun explore(apk: File): Map<String, String?> = explore(listOf(apk))

    /** base APK と split APK 群を対象に povo 向けシンボルを探索する。 */
    fun explore(apks: List<File>): Map<String, String?> {
        return DexKitNative.withBridge(apks) { bridge ->
            val bindings = classes.associate { "C:$it" to null }.toMutableMap<String, String?>()
            bindings["M:$SHAPE#m($COLOR_LIST)"] = null
            bindings["F:$STATE#c"] = null
            bindShape(bridge, bindings)
            bindings["C:$ADAPTER"] = listAdapter(bridge)
            val card = bridge.getClassData(CARD)
            if (card?.superClass?.name == "android.widget.FrameLayout" &&
                card.methods.any { it.name == "getCardBackgroundColor" && it.publicInstance(COLOR_LIST) } &&
                card.methods.any { it.name == "setCardBackgroundColor" && it.publicInstance("void", COLOR_LIST) }
            ) {
                bindings["C:$CARD"] = card.name
            }
            bindings
        }
    }

    private fun bindShape(bridge: DexKitBridge, bindings: MutableMap<String, String?>) {
        val shape = bridge.findClass {
            matcher {
                usingStrings(
                    listOf(
                        "Compatibility shadow requested but can't be drawn for all operations in this shape.",
                        "Invalid shadow bounds. Check that the treatments result in a valid path.",
                    )
                )
            }
        }.singleOrNull { it.superClass?.name == "android.graphics.drawable.Drawable" } ?: return
        if (shape.methods.none {
                it.name == "getConstantState" && it.publicInstance(CONSTANT_STATE)
            }) return

        val matches = shape.methods.mapNotNull { method ->
            if (!method.publicInstance("void", COLOR_LIST) ||
                method.invokes.none {
                    it.declaredClassName == shape.name && it.name == "onStateChange" &&
                        it.paramTypeNames == listOf("int[]") && it.returnTypeName == "boolean"
                }
            ) return@mapNotNull null
            val accesses = method.usingFields
            val fill = accesses.filter { it.usingType == FieldUsingType.Write }
                .map { it.field }
                .distinctBy { it.descriptor }
                .singleOrNull { field ->
                    field.typeName == COLOR_LIST && Modifier.isPublic(field.modifiers) &&
                        !Modifier.isStatic(field.modifiers) &&
                        field.declaredClass?.superClass?.name == CONSTANT_STATE &&
                        accesses.any {
                            it.usingType == FieldUsingType.Read && it.field.descriptor == field.descriptor
                        } &&
                        accesses.any {
                            it.usingType == FieldUsingType.Read && it.field.declaredClassName == shape.name &&
                                it.field.typeName == field.declaredClassName && !Modifier.isStatic(it.field.modifiers)
                        }
                } ?: return@mapNotNull null
            method to fill
        }
        val (setter, fill) = matches.singleOrNull() ?: return
        bindings["C:$SHAPE"] = shape.name
        bindings["C:$STATE"] = fill.declaredClassName
        bindings["M:$SHAPE#m($COLOR_LIST)"] = setter.name
        bindings["F:$STATE#c"] = fill.name
    }

    private fun listAdapter(bridge: DexKitBridge): String? {
        val adapter = bridge.findClass {
            matcher {
                usingStrings(
                    listOf(
                        "Cannot change whether this adapter has stable IDs while the adapter has registered observers.",
                        "RV OnBindView",
                        "RV CreateView",
                    )
                )
            }
        }.singleOrNull() ?: return null
        val binder = adapter.methods.singleOrNull { method ->
            val holder = method.paramTypeNames.firstOrNull() ?: return@singleOrNull false
            method.name == "bindViewHolder" && method.publicInstance("void", holder, "int") &&
                Modifier.isFinal(method.modifiers) && "RV OnBindView" in method.usingStrings &&
                method.usingFields.any {
                    val field = it.field
                    it.usingType == FieldUsingType.Read && field.declaredClassName == holder &&
                        field.name == "itemView" && field.typeName == "android.view.View" &&
                        Modifier.isPublic(field.modifiers) && !Modifier.isStatic(field.modifiers)
                }
        } ?: return null
        return binder.declaredClassName
    }

    private fun MethodData.publicInstance(returns: String, vararg params: String): Boolean =
        returnTypeName == returns && paramTypeNames == params.asList() &&
            Modifier.isPublic(modifiers) && !Modifier.isStatic(modifiers)
}

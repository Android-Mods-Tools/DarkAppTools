package net.ryuya_dev.darkapps.startup

import android.content.Context
import android.util.Log
import dev.ryuya.xposedkit.HotReloadGate
import dev.ryuya.xposedkit.UnlockGate
import net.ryuya_dev.darkapps.protectHost

/** 初回ロック解除を待つレシーバの解除確認も世代交代の条件にする。 */
internal class FirstUnlockGate(private val gate: HotReloadGate) {
    private var waiting = false

    fun run(context: Context, ready: () -> Unit) {
        if (gate.isRetired || waiting) return
        val host = context.applicationContext ?: context
        if (UnlockGate.isUnlocked(host)) {
            ready()
            return
        }
        waiting = true
        try {
            val handle = UnlockGate.whenUnlocked(
                host,
                onError = { Log.w("DarkAppTools", "初回ロック解除の監視に失敗しました", it) },
            ) {
                waiting = false
                if (!gate.isRetired) protectHost(ready)
            }
            gate.addRequiredRetireAction(handle)
        } catch (error: Throwable) {
            waiting = false
            throw error
        }
    }
}

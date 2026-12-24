package net.ryuya_dev.darkapps.startup

import android.content.Context
import android.util.Log
import dev.ryuya.xposedkit.CancelHandle
import dev.ryuya.xposedkit.UnlockGate
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** 初回ロック解除まで初期化を待ち、ホットリロードで退避した世代の待機を解除する。 */
internal class FirstUnlockGate {
    private val cancelled = AtomicBoolean(false)
    private val waiting = AtomicBoolean(false)
    private val cancelHandle = AtomicReference<CancelHandle?>(null)

    fun run(context: Context, ready: () -> Unit) {
        if (cancelled.get()) return
        val host = context.applicationContext ?: context
        if (UnlockGate.isUnlocked(host)) {
            ready()
            return
        }
        // ロック中にライフサイクル通知が重なってもレシーバは一つだけ登録する。
        if (!waiting.compareAndSet(false, true)) return
        val handle =
            try {
                UnlockGate.whenUnlocked(host) {
                    if (cancelled.get()) return@whenUnlocked
                    // ブロードキャストはフックの例外保護の外で届くため、ホストに例外を伝えない。
                    try {
                        ready()
                    } catch (error: Throwable) {
                        Log.e("FirstUnlockGate", "Deferred initialization stopped", error)
                    }
                }
            } catch (error: Throwable) {
                waiting.set(false)
                throw error
            }
        cancelHandle.set(handle)
        // 登録中に cancel() が先に完了した場合も、取得したレシーバを解除する。
        if (cancelled.get()) cancelHandle.getAndSet(null)?.cancel()
    }

    fun cancel() {
        cancelled.set(true)
        cancelHandle.getAndSet(null)?.cancel()
    }
}

package net.ryuya_dev.darkapps

import android.os.Handler
import android.os.Looper
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** 所有スレッドで解除処理を開始できなければ、退避を拒否する。 */
internal object MainThreadReload {
    fun run(main: Handler, retire: () -> Boolean): Boolean {
        if (Looper.myLooper() === main.looper) return retire()
        val state = AtomicInteger(WAITING)
        val complete = CountDownLatch(1)
        var result = false
        var failure: Throwable? = null
        val task = Runnable {
            if (!state.compareAndSet(WAITING, RUNNING)) return@Runnable
            try {
                result = retire()
            } catch (error: Throwable) {
                failure = error
            } finally {
                complete.countDown()
            }
        }
        if (!main.post(task)) return false
        var interrupted = false
        try {
            val completed = try {
                complete.await(750, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                interrupted = true
                false
            }
            if (!completed) {
                if (state.compareAndSet(WAITING, CANCELLED)) {
                    main.removeCallbacks(task)
                    return false
                }
                // 解除開始後の中断は旧世代を停止したままにするため、完了まで待つ。
                while (complete.count != 0L) {
                    try {
                        complete.await()
                    } catch (_: InterruptedException) {
                        interrupted = true
                    }
                }
            }
            failure?.let { throw it }
            return result
        } finally {
            if (interrupted) Thread.currentThread().interrupt()
        }
    }

    private const val WAITING = 0
    private const val RUNNING = 1
    private const val CANCELLED = 2
}

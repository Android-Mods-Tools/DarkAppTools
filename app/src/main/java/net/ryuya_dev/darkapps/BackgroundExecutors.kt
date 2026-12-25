package net.ryuya_dev.darkapps

import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** 直列処理用のワーカーを作り、待機時間を超えたスレッドを解放する。 */
internal object BackgroundExecutors {
    fun stop(worker: ThreadPoolExecutor, timeoutMillis: Long = 750): Boolean {
        worker.shutdownNow()
        return try {
            worker.awaitTermination(timeoutMillis, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
    }

    fun serial(
        name: String,
        daemon: Boolean = false,
        idleMillis: Long = 30_000,
    ): ThreadPoolExecutor =
        ThreadPoolExecutor(
                1,
                1,
                idleMillis,
                TimeUnit.MILLISECONDS,
                LinkedBlockingQueue<Runnable>(),
                { task -> Thread(task, name).apply { isDaemon = daemon } },
            )
            .apply { allowCoreThreadTimeOut(true) }
}

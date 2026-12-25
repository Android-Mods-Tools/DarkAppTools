package net.ryuya_dev.darkapps

import android.util.Log
import dev.ryuya.xposedkit.HookTransaction
import io.github.libxposed.api.error.HookFailedError

/** API 102 の登録失敗は Exception では捕捉できない。ホスト本体の呼び出しはここに含めない。 */
private inline fun hostFailure(action: () -> Unit): Throwable? = try {
    action()
    null
} catch (failure: HookFailedError) {
    failure
} catch (failure: LinkageError) {
    failure
} catch (failure: Throwable) {
    failure
}

internal inline fun protectHost(action: () -> Unit) {
    val failure = hostFailure(action) ?: return
    if (failure is VirtualMachineError) throw failure
    Log.w("DarkAppTools", "外観処理を中止しました", failure)
}

/** 登録に失敗した機能だけを巻き戻し、既に確定した機能は維持する。 */
internal inline fun registerHooks(
    transaction: HookTransaction,
    onFailure: (Throwable) -> Unit,
    register: () -> Unit,
): Boolean {
    val failure = hostFailure {
        register()
        transaction.commit()
    } ?: return true
    transaction.rollback()
    if (failure is VirtualMachineError) throw failure
    onFailure(failure)
    return false
}

internal inline fun <T> drawingOnly(dark: Boolean, original: () -> T, draw: () -> T): T =
    if (dark) draw() else original()

/** 期限を過ぎた処理と、取り消した世代の遅延通知を区別する。 */
internal class HostConnection(private val clock: () -> Long) {
    @Volatile private var generation = 0L
    @Volatile private var deadline = 0L
    @Volatile var pending = false
        private set

    fun begin(timeout: Long): Long {
        check(!pending)
        deadline = clock() + timeout
        pending = true
        return ++generation
    }

    fun active(token: Long) = generation == token && (!pending || clock() < deadline)

    fun complete(token: Long): Boolean {
        if (!pending || !active(token)) return false
        pending = false
        return true
    }

    fun cancel(token: Long = generation): Boolean {
        if (generation != token) return false
        generation++
        pending = false
        return true
    }
}

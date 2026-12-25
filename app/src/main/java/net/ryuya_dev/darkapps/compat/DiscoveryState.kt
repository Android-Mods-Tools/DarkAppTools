package net.ryuya_dev.darkapps.compat

/** パッケージごとの探索とリセットを管理する。呼び出し元の共通ロック内だけで更新する。 */
internal class DiscoveryState {
    private var epoch = 0L
    var resetting = false
        private set
    private var resetFailed = false
    private var identity: String? = null
    private var result: GenerationStore.Result? = null

    val pending get() = resetting || (identity != null && result == null)

    fun begin(key: String): Long? {
        if (resetting || resetFailed || identity == key) return null
        result = null
        identity = key
        return ++epoch
    }

    fun isCurrent(token: Long) = token == epoch && !resetting

    fun publish(token: Long, value: GenerationStore.Result): Boolean {
        if (!isCurrent(token)) return false
        result = value
        return true
    }

    fun reset(): Long {
        resetting = true
        identity = null
        result = null
        return ++epoch
    }

    fun cleared(token: Long, success: Boolean): Boolean {
        if (token != epoch) return false
        resetting = false
        resetFailed = !success
        if (!success) result = GenerationStore.Result("failed")
        return true
    }

    fun current(key: String) = result.takeIf { !resetting && (resetFailed || identity == key) }
}

/** ロック取得や永続化に失敗しても、同じプロセスでは失敗を確定結果として保持する。 */
internal inline fun discoverSafely(action: () -> GenerationStore.Result): GenerationStore.Result =
    try {
        action()
    } catch (failure: Throwable) {
        if (failure is VirtualMachineError) throw failure
        GenerationStore.Result("failed")
    }

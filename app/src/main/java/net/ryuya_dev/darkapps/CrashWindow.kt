package net.ryuya_dev.darkapps

import dev.ryuya.xposedkit.CrashGuardPolicy as KitCrashGuardPolicy
import dev.ryuya.xposedkit.CrashGuardState
import kotlin.jvm.JvmRecord
import kotlin.jvm.JvmStatic

/** 強制停止を除き、確認できたホストのクラッシュだけを集計する。 */
object CrashWindow {
    private const val WINDOW_MS = 120_000L

    @JvmStatic
    fun record(now: Long, start: Long, count: Int): CrashWindow.State? {
        if (now < start || now - start > WINDOW_MS || count == 0) return State(now, 1)
        // 共有側が加算しない上限到達後や範囲外の保存値でも、従来どおり確定分を加算する。
        if (count < 0 || count >= KitCrashGuardPolicy.DEFAULT_MAX_STRIKES) return State(start, count + 1)

        val current = CrashGuardState(strikes = count, lastAttemptAtMs = start)
        val (_, next) = KitCrashGuardPolicy.evaluateBegin(
            current = current,
            moduleVersion = current.moduleVersion,
            scopeSignature = current.scopeSignature,
            nowMs = now,
            strikeWindowMs = WINDOW_MS,
        )
        return State(next.windowStartAtMs, next.strikes)
    }

    @JvmRecord
    data class State(val start: Long, val count: Int) {
        fun blocked(): Boolean {
            return count >= KitCrashGuardPolicy.DEFAULT_MAX_STRIKES
        }

        override fun toString(): String = "State[start=$start, count=$count]"
    }
}

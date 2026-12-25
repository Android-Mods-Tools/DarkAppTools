package net.ryuya_dev.darkapps

/** 直近のクラッシュ時刻を発生順に最大三件分残す。 */
object CrashWindow {
    private const val WINDOW_MS = 120_000L
    private const val LIMIT = 3

    data class State(val timestamps: List<Long>) {
        val start get() = timestamps.firstOrNull() ?: 0L
        val count get() = timestamps.size
        fun blocked() = count >= LIMIT
    }

    /** 旧形式では個々の発生時刻が不明なため、既知の開始時刻で件数を引き継ぐ。 */
    fun restore(saved: String?, start: Long, count: Int): State {
        val times = saved?.split(',')?.mapNotNull(String::toLongOrNull)
        return State(times?.takeLast(LIMIT) ?: List(count.coerceIn(0, LIMIT)) { start })
    }

    fun record(now: Long, previous: State): State {
        val recent = previous.timestamps.filter { now >= it && now - it in 0..WINDOW_MS }
        return State((recent + now).takeLast(LIMIT))
    }
}

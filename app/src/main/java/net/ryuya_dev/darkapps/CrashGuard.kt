package net.ryuya_dev.darkapps

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageInfo
import android.os.Build
import android.os.Process
import android.util.Log

/** 前回の操作と同じプロセスで発生したクラッシュだけを集計する。 */
internal object CrashGuardPolicy {
    const val CRASH_OPERATION_WINDOW_MS = 120_000L
    const val ARM_THROTTLE_MS = 30_000L

    private val MODULE_MARKERS =
        listOf(
            "net.ryuya_dev.darkapps",
            "io.github.libxposed",
            "lsposed",
            "lspatch",
            "HookEntry",
            "HostAppearance",
            "UgreenAppearance",
            "PovoAppearance",
            "SesameAppearance",
            "SesameWebAppearance",
            "NativeAppearance",
            "DexSymbols",
        )

    /**
     * 手動リセット、モジュール更新、対象アプリ更新、または OS OTA (Build.FINGERPRINT) で
     * クラッシュ保護状態を自動解除すべきか判定する。
     */
    fun shouldAutoReset(
        reset: Long,
        savedReset: Long,
        moduleVersion: Int,
        savedModuleVersion: Int,
        hostVersion: Long,
        savedHostVersion: Long,
        fingerprint: String,
        savedFingerprint: String,
    ): Boolean {
        if (reset != savedReset) return true
        if (savedModuleVersion != moduleVersion) return true
        if (savedHostVersion > 0L && hostVersion > 0L && savedHostVersion != hostVersion) return true
        if (fingerprint.isNotEmpty() && savedFingerprint != fingerprint) return true
        return false
    }

    /**
     * ApplicationExitInfo の各属性から、このクラッシュを保護カウント対象にすべきか判定する。
     * 再起動までの経過時間ではなく、操作時刻とクラッシュ発生時刻の差分で判定する。
     */
    fun shouldCountCrash(
        reason: Int,
        exitTimestamp: Long,
        operationTimestamp: Long,
        consumedTimestamp: Long,
        importance: Int,
        description: String?,
        pid: Int,
        expectedPid: Int,
    ): Boolean {
        if (pid <= 0 || pid != expectedPid) return false
        val isJavaCrash = reason == ApplicationExitInfo.REASON_CRASH
        val isNativeCrash = reason == ApplicationExitInfo.REASON_CRASH_NATIVE
        if (!isJavaCrash && !isNativeCrash) return false
        if (operationTimestamp <= 0L) return false
        if (exitTimestamp < operationTimestamp) return false
        if (exitTimestamp - operationTimestamp >= CRASH_OPERATION_WINDOW_MS) return false
        if (exitTimestamp <= consumedTimestamp) return false

        // 終了トレースには過去の ANR も含まれるため、今回の終了説明と重要度だけを使う。
        return containsAnyMarker(description, MODULE_MARKERS) ||
            importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
    }

    private fun containsAnyMarker(text: String?, markers: List<String>): Boolean {
        if (text.isNullOrEmpty()) return false
        return markers.any { text.contains(it, ignoreCase = true) }
    }
}

/**
 * 確定したホストクラッシュ実績のみを追跡するクラッシュガード。
 * ホストの強制終了や再起動は行わず、UI スレッドをブロックせずに状態を永続化する。
 */
@SuppressLint("ApplySharedPref") // クラッシュ直前の記録を残すためバックグラウンド専用スレッドで commit() する。
class CrashGuard(
    context: Context,
    reset: Long,
    packageInfo: PackageInfo,
    private val active: () -> Boolean,
    private val onBlocked: () -> Unit,
) {
    private val prefs: SharedPreferences
    @Volatile private var blocked: Boolean
    @Volatile private var armedAt: Long = 0L

    init {
        prefs = context.getSharedPreferences("dark-apps.guard", 0)
        val savedModuleVersion = prefs.getInt("moduleVersion", 0)
        val savedHostVersion = prefs.getLong("hostVersion", 0L)
        val savedFingerprint = prefs.getString("fingerprint", "").orEmpty()
        val currentFingerprint = Build.FINGERPRINT.orEmpty()
        val currentHostVersion = packageInfo.longVersionCode
        val shouldReset =
            CrashGuardPolicy.shouldAutoReset(
                reset = reset,
                savedReset = prefs.getLong("reset", 0L),
                moduleVersion = BuildConfig.VERSION_CODE,
                savedModuleVersion = savedModuleVersion,
                hostVersion = currentHostVersion,
                savedHostVersion = savedHostVersion,
                fingerprint = currentFingerprint,
                savedFingerprint = savedFingerprint,
            )
        if (shouldReset) {
            check(active() && prefs
                .edit()
                .clear()
                .putLong("reset", reset)
                .putInt("moduleVersion", BuildConfig.VERSION_CODE)
                .putLong("hostVersion", currentHostVersion)
                .putString("fingerprint", currentFingerprint)
                .commit())
        }
        blocked = prefs.getBoolean("blocked", false)
        val pid = prefs.getInt("pid", -1)
        val operation = prefs.getLong("operation", 0L)
        val consumed = prefs.getLong("consumed", 0L)
        if (pid > 0 && pid != Process.myPid() && operation > 0L) {
            val exits =
                context
                    .getSystemService(ActivityManager::class.java)
                    ?.getHistoricalProcessExitReasons(context.packageName, pid, 4)
                    .orEmpty()
            for (exit in exits) {
                val exitTimestamp = exit.timestamp
                if (exitTimestamp < operation || exitTimestamp <= consumed) continue
                val reason = exit.reason
                if (exit.pid != pid) continue
                if (
                    CrashGuardPolicy.shouldCountCrash(
                        reason = reason,
                        exitTimestamp = exitTimestamp,
                        operationTimestamp = operation,
                        consumedTimestamp = consumed,
                        importance = exit.importance,
                        description = exit.description,
                        pid = exit.pid,
                        expectedPid = pid,
                    )
                ) {
                    val prior = CrashWindow.restore(
                        prefs.getString("timestamps", null),
                        prefs.getLong("start", 0L),
                        prefs.getInt("count", 0),
                    )
                    val state = CrashWindow.record(exitTimestamp, prior)
                    blocked = blocked || state.blocked()
                    check(active() && prefs.edit()
                        .putString("timestamps", state.timestamps.joinToString(","))
                        .putLong("start", state.start)
                        .putInt("count", state.count)
                        .putLong("consumed", exitTimestamp)
                        .putBoolean("blocked", blocked)
                        .commit())
                }
                break
            }
        }
    }

    /** 現在の起動で外観適用が許可されているかどうかを返す。 */
    fun allowed(): Boolean = !blocked && active()

    /**
     * 稼働時刻をバックグラウンド専用エグゼキュータで非同期永続化する。
     * UI スレッドのレイアウトコールバックをブロックせず、保存失敗時は例外を投げず安全側 (blocked) に倒す。
     */
    fun arm() {
        if (!allowed()) return
        val now = System.currentTimeMillis()
        val lastArmed = armedAt
        if (lastArmed != 0L && now >= lastArmed && now - lastArmed < CrashGuardPolicy.ARM_THROTTLE_MS) {
            return
        }
        armedAt = now
        val pid = Process.myPid()
        submit {
            if (!allowed()) return@submit
            val stored =
                runCatching {
                    val editor = prefs.edit().putInt("pid", pid).putLong("operation", now)
                    active() && editor.commit()
                }.getOrDefault(false)
            if (!stored && active()) {
                blocked = true
                onBlocked()
                Log.w("DarkAppTools", "クラッシュガード状態の保存に失敗したため外観適用を抑止します")
            }
        }
    }

    companion object {
        internal fun submit(action: () -> Unit) {
            if (sharedExecutor.isShutdown) return
            try {
                sharedExecutor.execute { protectHost(action) }
            } catch (_: java.util.concurrent.RejectedExecutionException) {
                // 退避と競合した旧世代からの送信を破棄する。
            }
        }

        internal fun retire() = BackgroundExecutors.stop(sharedExecutor)

        private val sharedExecutor = BackgroundExecutors.serial("CrashGuardStore", daemon = true)
    }
}

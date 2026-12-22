package net.ryuya_dev.darkapps

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Process
import android.util.Log
import dev.ryuya.xposedkit.CrashGuardPolicy as KitCrashGuardPolicy
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executor

/**
 * クラッシュ保護の判定ロジックを集約した純粋ヘルパー。
 * Android フレームワーク依存を避けて単体テスト可能に保つ。
 * [ApplicationExitInfo] のスタックトレースなどから計上対象を選び、
 * [CrashWindow] を通じて [KitCrashGuardPolicy] に回数の計算を委ねる。
 * 判定結果は [CrashGuard] が従来の [SharedPreferences] に保存する。
 */
internal object CrashGuardPolicy {
    const val CRASH_OPERATION_WINDOW_MS = 120_000L
    const val ARM_THROTTLE_MS = 30_000L
    const val MAX_TRACE_BYTES = 64 * 1024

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

    private val UI_HOOK_SURFACE_MARKERS =
        listOf(
            "android.view.",
            "android.widget.",
            "android.graphics.",
            "android.content.res.",
            "android.webkit.",
            "android.app.Activity",
            "android.app.Instrumentation",
            "android.app.Dialog",
            "androidx.compose.",
            "androidx.recyclerview.",
            "androidx.cardview.",
            "com.facebook.react.",
            "com.BV.LinearGradient.",
            "com.horcrux.svg.",
            "com.ugreen.uikit.drawable.",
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
        traceText: String?,
    ): Boolean {
        val isJavaCrash = reason == ApplicationExitInfo.REASON_CRASH
        val isNativeCrash = reason == ApplicationExitInfo.REASON_CRASH_NATIVE
        if (!isJavaCrash && !isNativeCrash) return false
        if (operationTimestamp <= 0L) return false
        if (exitTimestamp < operationTimestamp) return false
        if (exitTimestamp - operationTimestamp >= CRASH_OPERATION_WINDOW_MS) return false
        if (exitTimestamp <= consumedTimestamp) return false

        // モジュール自身がスタックトレースや説明文に現れている場合は重要度に関係なく必ず計上する。
        if (containsAnyMarker(traceText, MODULE_MARKERS) || containsAnyMarker(description, MODULE_MARKERS)) {
            return true
        }

        // プレゼンテーション専用フックのため、モジュール関与が確認できないバックグラウンド/キャッシュ終了は誤カウントを避ける。
        val isForegroundOrVisible =
            importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
        if (!isForegroundOrVisible) return false

        // Java クラッシュでスタックトレースが取得できた場合は、UI/描画/テーマ系フレームの関与を確認する。
        if (isJavaCrash && !traceText.isNullOrBlank()) {
            val hasStackFrames = traceText.contains("\tat ") || traceText.contains("at ")
            if (hasStackFrames && !containsAnyMarker(traceText, UI_HOOK_SURFACE_MARKERS)) {
                return false
            }
        }
        return true
    }

    /** トレースストリームを上限バイト数まで安全に読み込む。 */
    fun readTraceBounded(stream: InputStream?, maxBytes: Int = MAX_TRACE_BYTES): String? {
        if (stream == null) return null
        return runCatching {
            stream.use { input ->
                val buffer = ByteArray(4096)
                val out = java.io.ByteArrayOutputStream()
                var remaining = maxBytes
                while (remaining > 0) {
                    val read = input.read(buffer, 0, minOf(buffer.size, remaining))
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    remaining -= read
                }
                out.toString(StandardCharsets.UTF_8.name())
            }
        }.getOrNull()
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
    private val persistenceExecutor: Executor = sharedExecutor,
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
        val currentHostVersion =
            runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
            }.getOrDefault(0L)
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
            prefs
                .edit()
                .clear()
                .putLong("reset", reset)
                .putInt("moduleVersion", BuildConfig.VERSION_CODE)
                .putLong("hostVersion", currentHostVersion)
                .putString("fingerprint", currentFingerprint)
                .commit()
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
                val traceText =
                    if (reason == ApplicationExitInfo.REASON_CRASH) {
                        CrashGuardPolicy.readTraceBounded(
                            runCatching { exit.traceInputStream }.getOrNull(),
                        )
                    } else {
                        null
                    }
                if (
                    CrashGuardPolicy.shouldCountCrash(
                        reason = reason,
                        exitTimestamp = exitTimestamp,
                        operationTimestamp = operation,
                        consumedTimestamp = consumed,
                        importance = exit.importance,
                        description = exit.description,
                        traceText = traceText,
                    )
                ) {
                    val state =
                        checkNotNull(
                            CrashWindow.record(
                                exitTimestamp,
                                prefs.getLong("start", 0L),
                                prefs.getInt("count", 0),
                            ),
                        )
                    blocked = blocked || state.blocked()
                    prefs
                        .edit()
                        .putLong("start", state.start)
                        .putInt("count", state.count)
                        .putLong("consumed", exitTimestamp)
                        .putBoolean("blocked", blocked)
                        .commit()
                }
                break
            }
        }
    }

    /** 現在の起動で外観適用が許可されているかどうかを返す。 */
    fun allowed(): Boolean = !blocked

    /**
     * 稼働時刻をバックグラウンド専用エグゼキュータで非同期永続化する。
     * UI スレッドのレイアウトコールバックをブロックせず、保存失敗時は例外を投げず安全側 (blocked) に倒す。
     */
    fun arm() {
        if (blocked) return
        val now = System.currentTimeMillis()
        val lastArmed = armedAt
        if (lastArmed != 0L && now >= lastArmed && now - lastArmed < CrashGuardPolicy.ARM_THROTTLE_MS) {
            return
        }
        armedAt = now
        val pid = Process.myPid()
        persistenceExecutor.execute {
            if (blocked) return@execute
            val stored =
                runCatching {
                    prefs.edit().putInt("pid", pid).putLong("operation", now).commit()
                }.getOrDefault(false)
            if (!stored) {
                blocked = true
                Log.w("DarkAppTools", "クラッシュガード状態の保存に失敗したため外観適用を抑止します")
            }
        }
    }

    companion object {
        private val sharedExecutor = BackgroundExecutors.serial("CrashGuardStore", daemon = true)
    }
}

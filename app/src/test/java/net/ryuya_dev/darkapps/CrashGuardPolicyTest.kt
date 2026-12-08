package net.ryuya_dev.darkapps

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import java.io.ByteArrayInputStream
import org.junit.Assert.*
import org.junit.Test

/** CrashGuardPolicy の自動リセット条件およびクラッシュ誤カウント緩和ロジックを検証する単体テスト。 */
class CrashGuardPolicyTest {
    @Test
    fun autoResetTriggersOnResetModuleHostOrFingerprintChange() {
        assertFalse(
            CrashGuardPolicy.shouldAutoReset(
                reset = 10L,
                savedReset = 10L,
                moduleVersion = 64,
                savedModuleVersion = 64,
                hostVersion = 956L,
                savedHostVersion = 956L,
                fingerprint = "fp-a",
                savedFingerprint = "fp-a",
            ),
        )
        // OS OTA による Build.FINGERPRINT 変化で自動リセットされる。
        assertTrue(
            CrashGuardPolicy.shouldAutoReset(
                reset = 10L,
                savedReset = 10L,
                moduleVersion = 64,
                savedModuleVersion = 64,
                hostVersion = 956L,
                savedHostVersion = 956L,
                fingerprint = "fp-b",
                savedFingerprint = "fp-a",
            ),
        )
        // モジュール更新・対象アプリ更新・手動リセットでも自動リセットされる。
        assertTrue(
            CrashGuardPolicy.shouldAutoReset(
                reset = 11L,
                savedReset = 10L,
                moduleVersion = 64,
                savedModuleVersion = 64,
                hostVersion = 956L,
                savedHostVersion = 956L,
                fingerprint = "fp-a",
                savedFingerprint = "fp-a",
            ),
        )
        assertTrue(
            CrashGuardPolicy.shouldAutoReset(
                reset = 10L,
                savedReset = 10L,
                moduleVersion = 65,
                savedModuleVersion = 64,
                hostVersion = 956L,
                savedHostVersion = 956L,
                fingerprint = "fp-a",
                savedFingerprint = "fp-a",
            ),
        )
        assertTrue(
            CrashGuardPolicy.shouldAutoReset(
                reset = 10L,
                savedReset = 10L,
                moduleVersion = 64,
                savedModuleVersion = 64,
                hostVersion = 957L,
                savedHostVersion = 956L,
                fingerprint = "fp-a",
                savedFingerprint = "fp-a",
            ),
        )
    }

    @Test
    fun countsCrashWithinOperationWindowEvenWhenRelaunchedLater() {
        val operation = 1_000_000L
        val crashTime = operation + 5_000L
        // 現在時刻が何分後であっても、exitTimestamp - operation < 120s であれば見逃さない。
        assertTrue(
            CrashGuardPolicy.shouldCountCrash(
                reason = ApplicationExitInfo.REASON_CRASH,
                exitTimestamp = crashTime,
                operationTimestamp = operation,
                consumedTimestamp = 0L,
                importance = ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND,
                description = null,
                traceText = null,
            ),
        )
        // 操作から 120 秒以上経過した後のクラッシュは対象外。
        assertFalse(
            CrashGuardPolicy.shouldCountCrash(
                reason = ApplicationExitInfo.REASON_CRASH,
                exitTimestamp = operation + 120_000L,
                operationTimestamp = operation,
                consumedTimestamp = 0L,
                importance = ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND,
                description = null,
                traceText = null,
            ),
        )
    }

    @Test
    fun filtersUnrelatedJavaCrashesAndBackgroundCrashesWhileKeepingModuleAndUiCrashes() {
        val operation = 10_000L
        val crashTime = 15_000L

        // 無関係なバックグラウンド同期系 Java クラッシュは誤カウントしない。
        val unrelatedTrace =
            """
            java.lang.IllegalStateException: database locked
                at com.example.sync.SyncWorker.run(SyncWorker.java:42)
                at okhttp3.RealCall.execute(RealCall.kt:99)
            """.trimIndent()
        assertFalse(
            CrashGuardPolicy.shouldCountCrash(
                reason = ApplicationExitInfo.REASON_CRASH,
                exitTimestamp = crashTime,
                operationTimestamp = operation,
                consumedTimestamp = 0L,
                importance = ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND,
                description = "sync failure",
                traceText = unrelatedTrace,
            ),
        )

        // モジュール関与があるスタックトレースはバックグラウンド重要度でも必ずカウントする。
        val moduleTrace =
            """
            java.lang.NullPointerException
                at net.ryuya_dev.darkapps.UgreenAppearance.styleCard(UgreenAppearance.kt:75)
            """.trimIndent()
        assertTrue(
            CrashGuardPolicy.shouldCountCrash(
                reason = ApplicationExitInfo.REASON_CRASH,
                exitTimestamp = crashTime,
                operationTimestamp = operation,
                consumedTimestamp = 0L,
                importance = ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED,
                description = null,
                traceText = moduleTrace,
            ),
        )

        // フォアグラウンドで UI/描画フレームを含む Java クラッシュは間接起因を考慮しカウントする。
        val uiTrace =
            """
            java.lang.RuntimeException: draw failed
                at android.view.View.draw(View.java:24000)
                at android.graphics.drawable.Drawable.draw(Drawable.java:300)
            """.trimIndent()
        assertTrue(
            CrashGuardPolicy.shouldCountCrash(
                reason = ApplicationExitInfo.REASON_CRASH,
                exitTimestamp = crashTime,
                operationTimestamp = operation,
                consumedTimestamp = 0L,
                importance = ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE,
                description = null,
                traceText = uiTrace,
            ),
        )

        // キャッシュ状態のネイティブクラッシュ（モジュール言及なし）は誤カウントしない。
        assertFalse(
            CrashGuardPolicy.shouldCountCrash(
                reason = ApplicationExitInfo.REASON_CRASH_NATIVE,
                exitTimestamp = crashTime,
                operationTimestamp = operation,
                consumedTimestamp = 0L,
                importance = ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED,
                description = "SIGSEGV in background",
                traceText = null,
            ),
        )

        // フォアグラウンドのネイティブクラッシュはフェイルセーフでカウントする。
        assertTrue(
            CrashGuardPolicy.shouldCountCrash(
                reason = ApplicationExitInfo.REASON_CRASH_NATIVE,
                exitTimestamp = crashTime,
                operationTimestamp = operation,
                consumedTimestamp = 0L,
                importance = ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND,
                description = null,
                traceText = null,
            ),
        )
    }

    @Test
    fun readTraceBoundedCapsReadLength() {
        val payload = "A".repeat(128)
        val result = CrashGuardPolicy.readTraceBounded(ByteArrayInputStream(payload.toByteArray()), maxBytes = 32)
        assertEquals(32, result?.length)
    }
}

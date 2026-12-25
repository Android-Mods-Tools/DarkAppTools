package net.ryuya_dev.darkapps

import android.app.ActivityManager
import android.app.ApplicationExitInfo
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
                pid = 42, expectedPid = 42,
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
                pid = 42, expectedPid = 42,
            ),
        )
    }

    @Test
    fun usesOnlyTheMatchingExitAndItsOwnDescription() {
        fun counted(importance: Int, description: String?, pid: Int = 42) =
            CrashGuardPolicy.shouldCountCrash(
                ApplicationExitInfo.REASON_CRASH, 15_000, 10_000, 0, importance, description, pid, 42,
            )
        val background = ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED
        assertFalse(counted(background, "sync failure"))
        assertTrue(counted(background, "net.ryuya_dev.darkapps.HostAppearance"))
        assertFalse(counted(background, "HostAppearance", pid = 41))
        assertTrue(counted(ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE, null))
    }
}

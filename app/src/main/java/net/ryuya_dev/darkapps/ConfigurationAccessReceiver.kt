package net.ryuya_dev.darkapps

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.NameNotFoundException

/** 起動時の準備を無効にしても更新時の権限更新とホストからの要求は受け付ける。 */
class ConfigurationAccessReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.getAction()
        if (Intent.ACTION_MY_PACKAGE_REPLACED == action) {
            ConfigurationAccess.grant(context)
            return
        }
        val sender = getSentFromUid()
        for (app in SupportedApp.entries) {
            try {
                if (
                    sender == context.getPackageManager().getApplicationInfo(app.packageName, 0).uid
                ) {
                    ConfigurationAccess.grant(context, app)
                    return
                }
            } catch (unavailable: NameNotFoundException) {}
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED || !BootSettings.enabled(context)) return
        ConfigurationAccess.grant(context)
        val pending = goAsync()
        BackgroundExecutors.serial("BootPreparation").execute {
            try {
                context.contentResolver.call(ConfigurationAccess.dexkitUri, "status", null, null)
            } catch (_: RuntimeException) {
                // 初回のホスト要求時にも準備できる。
            } finally {
                pending.finish()
            }
        }
    }
}

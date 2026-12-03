package net.ryuya_dev.darkapps.compat

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import net.ryuya_dev.darkapps.ConfigurationAccess
import net.ryuya_dev.darkapps.SupportedApp

/** Prepares a newly installed/updated target; it does not poll or restart that application. */
class DexKitPackageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in setOf(Intent.ACTION_PACKAGE_ADDED, Intent.ACTION_PACKAGE_REPLACED))
            return
        val app = SupportedApp.find(intent.data?.schemeSpecificPart) ?: return
        ConfigurationAccess.grant(context, app)
        context.contentResolver.call(
            Uri.parse("content://${context.packageName}.dexkit/ready"),
            "status",
            null,
            null,
        )
    }
}

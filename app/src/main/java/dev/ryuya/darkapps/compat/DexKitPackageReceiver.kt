package dev.ryuya.darkapps.compat

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import dev.ryuya.darkapps.ConfigurationAccess
import dev.ryuya.darkapps.SupportedApp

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

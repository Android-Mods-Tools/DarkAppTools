package net.ryuya_dev.darkapps

import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager.NameNotFoundException
import android.app.BroadcastOptions
import android.net.Uri
import android.util.Log
import kotlin.jvm.JvmStatic

/* A narrow URI grant also makes the preferences provider visible to the scoped app. */
object ConfigurationAccess {
    internal val dexkitUri: Uri = Uri.parse("content://${BuildConfig.APPLICATION_ID}.dexkit/ready")

    @JvmStatic
    fun grant(context: Context) {
        for (app in SupportedApp.entries) grant(context, app)
    }

    fun grant(context: Context, app: SupportedApp) {
        try {
            context.packageManager.getApplicationInfo(app.packageName, 0)
            context.grantUriPermission(
                app.packageName,
                app.uri(),
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
            context.grantUriPermission(
                app.packageName,
                dexkitUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
            if (app == SupportedApp.SESAME)
                Log.i("DarkAppTools", "Sesame configuration URI grant issued")
        } catch (unavailable: NameNotFoundException) {
            // One supported app may be absent while the others remain available.
            if (app == SupportedApp.SESAME) Log.w("DarkAppTools", "Sesame package not visible", unavailable)
        } catch (unavailable: SecurityException) {
            if (app == SupportedApp.SESAME) Log.w("DarkAppTools", "Sesame URI grant denied", unavailable)
        }
    }

    internal fun request(context: Context) {
        val intent = Intent().setComponent(
            ComponentName(BuildConfig.APPLICATION_ID, ConfigurationAccessReceiver::class.java.name),
        )
        context.sendBroadcast(
            intent,
            null,
            BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle(),
        )
    }
}

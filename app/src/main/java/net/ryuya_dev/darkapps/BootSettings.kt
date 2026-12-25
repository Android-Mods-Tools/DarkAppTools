package net.ryuya_dev.darkapps

import android.content.Context
import android.content.ComponentName
import android.content.pm.PackageManager

/** 起動時の準備だけを切り替え、明示的な設定要求は常に受け付ける。 */
internal object BootSettings {
    private const val PREFERENCES = "startup"
    private const val ENABLED = "start_on_boot"

    fun enabled(context: Context): Boolean =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getBoolean(ENABLED, true)

    fun sync(context: Context, enabled: Boolean = enabled(context)) {
        val receiver = ComponentName(context, BootReceiver::class.java)
        val state = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        val manager = context.packageManager
        if (manager.getComponentEnabledSetting(receiver) != state)
            manager.setComponentEnabledSetting(receiver, state, PackageManager.DONT_KILL_APP)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        sync(context, enabled)
        context
            .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(ENABLED, enabled)
            .apply()
    }
}

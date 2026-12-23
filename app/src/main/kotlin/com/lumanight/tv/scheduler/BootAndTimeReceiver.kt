package com.lumanight.tv.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.lumanight.tv.LumaNightApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Re-evaluates schedule and restores overlay service after TV reboot, app update,
 * or clock/timezone changes. Also detects the Android 14+ Google TV reboot overlay-reset bug.
 */
class BootAndTimeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in SUPPORTED_ACTIONS) return

        val pendingResult = goAsync()
        val app = context.applicationContext as LumaNightApplication
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val settings = app.settingsRepository.settingsFlow.first()
                if ((settings.filterEnabled || settings.isAutomatic) && !Settings.canDrawOverlays(app)) {
                    ReminderNotice.showPermissionReset(app)
                }
                app.scheduleManager.syncRuntimeState(settings)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
    }
}

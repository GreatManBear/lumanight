package com.lumanight.tv.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lumanight.tv.LumaNightApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Receives AlarmManager window triggers to step fades or switch Day/Evening/Night phases.
 */
class ScheduleAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NightScheduleManager.ACTION_EVALUATE_SCHEDULE) return
        val pendingResult = goAsync()
        val app = context.applicationContext as LumaNightApplication
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val settings = app.settingsRepository.settingsFlow.first()
                app.scheduleManager.syncRuntimeState(settings)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

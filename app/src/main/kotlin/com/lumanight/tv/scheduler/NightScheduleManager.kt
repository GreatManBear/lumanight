package com.lumanight.tv.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.lumanight.tv.LumaNightApplication
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.service.NightFilterService
import java.time.ZonedDateTime

/**
 * Schedules time-of-day transition windows with AlarmManager (Play-Store-safe setWindow)
 * and keeps NightFilterService synchronized with manual, auto-sleep, drift, and scheduled states.
 */
class NightScheduleManager(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun syncRuntimeState(settings: AppSettings) {
        val now = ZonedDateTime.now()
        val app = context.applicationContext as LumaNightApplication
        val evaluation = app.evaluateNow(settings)

        if (settings.scheduleEnabled) {
            scheduleNextEvaluationAlarm(ScheduleCalculator.nextAlarmTriggerTime(now, settings))
        } else {
            cancelScheduledAlarm()
        }

        val curtainActiveOrPending = app.overlayManager.isCurtainActiveOrRequested()

        val shouldRunService = evaluation.effectiveEnabled ||
            settings.isAutomatic ||
            settings.driftStartEpochMillis > 0L ||
            curtainActiveOrPending

        if (shouldRunService) {
            val started = startOrRefreshService()
            if (started || !app.overlayManager.hasOverlayPermission()) {
                ReminderNotice.cancelBlockedStart(context)
            } else if (evaluation.effectiveEnabled && !app.overlayManager.isFilterShowing) {
                // Android 15+ can refuse a start from the background. Say so instead of silently staying bright.
                ReminderNotice.showBlockedStart(context)
            }
        } else {
            context.stopService(Intent(context, NightFilterService::class.java))
            // If Android killed the app earlier, the service isn't there to put the brightness back.
            app.overlayManager.restoreSystemBrightnessIfSaved()
            app.deepControls?.release()
        }
    }

    /** [triggerAt] is null when no night is planned, so there is nothing to wake up for. */
    fun scheduleNextEvaluationAlarm(triggerAt: ZonedDateTime?) {
        if (triggerAt == null) {
            cancelScheduledAlarm()
            return
        }
        val pendingIntent = createAlarmPendingIntent()
        val triggerMillis = triggerAt.toInstant().toEpochMilli()
        runCatching {
            alarmManager.setWindow(
                AlarmManager.RTC_WAKEUP,
                triggerMillis,
                ALARM_WINDOW_MILLIS,
                pendingIntent,
            )
        }
    }

    fun cancelScheduledAlarm() {
        alarmManager.cancel(createAlarmPendingIntent())
    }

    fun startOrRefreshService(): Boolean {
        val intent = Intent(context, NightFilterService::class.java).apply {
            action = NightFilterService.ACTION_SYNC_STATE
        }
        return runCatching {
            ContextCompat.startForegroundService(context, intent)
        }.isSuccess
    }

    private fun createAlarmPendingIntent(): PendingIntent {
        val intent = Intent(context, ScheduleAlarmReceiver::class.java).apply {
            action = ACTION_EVALUATE_SCHEDULE
        }
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val ACTION_EVALUATE_SCHEDULE = "com.lumanight.tv.action.EVALUATE_SCHEDULE"
        private const val ALARM_REQUEST_CODE = 4201
        private const val ALARM_WINDOW_MILLIS = 60_000L
    }
}

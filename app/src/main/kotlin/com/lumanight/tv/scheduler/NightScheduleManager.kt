package com.lumanight.tv.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.lumanight.tv.LumaNightApplication
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.service.NightFilterService
import com.lumanight.tv.widget.NightWidget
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
        keepWatch(settings.isAutomatic)

        val curtainActiveOrPending = app.overlayManager.isCurtainActiveOrRequested()

        val shouldRunService = evaluation.effectiveEnabled ||
            settings.isAutomatic ||
            settings.driftStartEpochMillis > 0L ||
            settings.isOutside(now.toInstant().toEpochMilli()) ||
            curtainActiveOrPending

        if (shouldRunService) {
            // Android 15+ can refuse a start from the background. The next tap on a tile, a widget or the app fixes it.
            startOrRefreshService()
        } else {
            // A running service sees the same settings and ends itself. Stopping it from here could cut off a start
            // that is still on its way, which crashes the app on slow devices.
            // If Android killed the app earlier, the service isn't there to put the brightness back.
            app.overlayManager.restoreSystemBrightnessIfSaved()
            app.deepControls?.release()
        }
        NightWidget.refresh(context)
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

    /**
     * Some TVs (seen on a Hisense) end every app when they go to standby and block it from starting until they are on
     * again. The alarm for the evening is then lost, and with it every one after it. This one repeats by itself, and
     * as it never wakes the device, it comes right after the device woke up.
     */
    private fun keepWatch(automatic: Boolean) {
        val pendingIntent = createAlarmPendingIntent(WATCH_REQUEST_CODE)
        if (!automatic) return alarmManager.cancel(pendingIntent)
        runCatching {
            alarmManager.setInexactRepeating(
                AlarmManager.RTC,
                System.currentTimeMillis() + AlarmManager.INTERVAL_FIFTEEN_MINUTES,
                AlarmManager.INTERVAL_FIFTEEN_MINUTES,
                pendingIntent,
            )
        }
    }

    fun startOrRefreshService(): Boolean {
        val intent = Intent(context, NightFilterService::class.java).apply {
            action = NightFilterService.ACTION_SYNC_STATE
        }
        return runCatching {
            ContextCompat.startForegroundService(context, intent)
        }.isSuccess
    }

    private fun createAlarmPendingIntent(requestCode: Int = ALARM_REQUEST_CODE): PendingIntent {
        val intent = Intent(context, ScheduleAlarmReceiver::class.java).apply {
            action = ACTION_EVALUATE_SCHEDULE
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val ACTION_EVALUATE_SCHEDULE = "com.lumanight.tv.action.EVALUATE_SCHEDULE"
        private const val ALARM_REQUEST_CODE = 4201
        private const val WATCH_REQUEST_CODE = 4202
        private const val ALARM_WINDOW_MILLIS = 60_000L
    }
}

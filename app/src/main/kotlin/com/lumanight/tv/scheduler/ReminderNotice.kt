package com.lumanight.tv.scheduler

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.lumanight.tv.MainActivity
import com.lumanight.tv.R

/** Notices for the two cases where the filter can't come back by itself. Tapping one opens the app, which fixes it. */
object ReminderNotice {
    private const val CHANNEL_ID = "lumanight_boot_notice"
    private const val PERMISSION_RESET_ID = 202
    private const val BLOCKED_START_ID = 203

    fun showPermissionReset(context: Context) = show(
        context,
        PERMISSION_RESET_ID,
        title = context.getString(R.string.app_name) + " needs overlay re-approval",
        text = "Your device cleared 'Display over other apps' on reboot. Tap to restore night dimming.",
    )

    fun showBlockedStart(context: Context) = show(
        context,
        BLOCKED_START_ID,
        title = "Night filter is waiting",
        text = "Android stopped it from starting by itself. Tap to turn it on.",
    )

    fun cancelBlockedStart(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(BLOCKED_START_ID)
    }

    private fun show(context: Context, id: Int, title: String, text: String) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Permission Reminders", NotificationManager.IMPORTANCE_LOW),
            )
        }
        val openApp = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            id,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_night_tile)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .build(),
        )
    }
}

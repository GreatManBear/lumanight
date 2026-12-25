package com.lumanight.tv.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.lumanight.tv.LumaNightApplication
import com.lumanight.tv.MainActivity
import com.lumanight.tv.R
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** A small widget with one switch: Outside mode. */
class OutsideWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context, always = true)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        refresh(context, always = true)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TOGGLE) return super.onReceive(context, intent)
        val app = context.applicationContext as LumaNightApplication
        if (!app.overlayManager.hasOverlayPermission()) return refresh(context, always = true)
        val pending = goAsync()
        app.appScope.launch {
            try {
                app.setOutside(!app.settingsRepository.settingsFlow.first().isOutside(System.currentTimeMillis()))
            } finally {
                pending.finish()
            }
        }
    }

    private data class Shown(val allowed: Boolean, val minutesLeft: Int?)

    companion object {
        private const val ACTION_TOGGLE = "TOGGLE_OUTSIDE"
        private const val WIDTH_FOR_TEXT = 120f
        private var last: Shown? = null

        /** Called on every change of state. Cheap when nothing is different or no widget is placed. */
        fun refresh(context: Context, always: Boolean = false) {
            val app = context.applicationContext as LumaNightApplication
            val manager = AppWidgetManager.getInstance(app) ?: return // some TVs have no widgets at all
            val ids = runCatching { manager.getAppWidgetIds(ComponentName(app, OutsideWidget::class.java)) }.getOrNull()
            if (ids == null || ids.isEmpty()) return
            app.appScope.launch {
                val shown = Shown(
                    allowed = app.overlayManager.hasOverlayPermission(),
                    minutesLeft = app.settingsRepository.settingsFlow.first().outsideMinutesLeft(System.currentTimeMillis()),
                )
                if (!always && shown == last) return@launch
                last = shown
                ids.forEach { manager.updateAppWidget(it, views(app, shown, manager.getAppWidgetOptions(it))) }
            }
        }

        private fun views(context: Context, shown: Shown, options: Bundle): RemoteViews {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                return RemoteViews(listOf(40f, WIDTH_FOR_TEXT).associate { SizeF(it, 40f) to build(context, shown, it) })
            }
            return build(context, shown, options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, WIDTH_FOR_TEXT.toInt()).toFloat())
        }

        private fun build(context: Context, shown: Shown, width: Float): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_outside)
            val on = shown.allowed && shown.minutesLeft != null
            val status = when {
                !shown.allowed -> context.getString(R.string.widget_set_up)
                shown.minutesLeft != null -> context.getString(R.string.outside_widget_left, shown.minutesLeft)
                else -> context.getString(R.string.outside_widget_off)
            }
            views.setInt(R.id.outside_icon, "setBackgroundResource", if (on) R.drawable.widget_circle_on else R.drawable.widget_circle_off)
            views.setInt(R.id.outside_icon, "setColorFilter", if (on) NightWidget.ON_ICON else NightWidget.CREAM)
            views.setViewVisibility(R.id.outside_text, if (width >= WIDTH_FOR_TEXT) View.VISIBLE else View.GONE)
            views.setTextViewText(R.id.outside_status, status)
            views.setContentDescription(
                android.R.id.background,
                context.getString(R.string.tile_outside_label) + if (on) ", on, $status" else ", off",
            )
            views.setOnClickPendingIntent(android.R.id.background, onTap(context, shown.allowed))
            return views
        }

        /** Without the overlay permission it opens the app, which explains what is missing. */
        private fun onTap(context: Context, allowed: Boolean): PendingIntent = if (allowed) {
            PendingIntent.getBroadcast(
                context, 0, Intent(context, OutsideWidget::class.java).setAction(ACTION_TOGGLE), PendingIntent.FLAG_IMMUTABLE,
            )
        } else {
            PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        }
    }
}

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
import androidx.annotation.IdRes
import com.lumanight.tv.LumaNightApplication
import com.lumanight.tv.MainActivity
import com.lumanight.tv.QuickActionActivity
import com.lumanight.tv.R
import com.lumanight.tv.engine.AutoSleepResolver
import com.lumanight.tv.model.AutoLevel
import com.lumanight.tv.scheduler.phoneStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * One home screen widget that grows with its size: the filter alone, then automatic, extra dim, the black screen and
 * Outside mode next to it, and with two rows also the status, the strengths and the sleep timer.
 */
class NightWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context, always = true)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        refresh(context, always = true)

    override fun onReceive(context: Context, intent: Intent) {
        val tap = Tap.entries.firstOrNull { it.name == intent.action } ?: return super.onReceive(context, intent)
        val app = context.applicationContext as LumaNightApplication
        if (!app.overlayManager.hasOverlayPermission()) return refresh(context, always = true)
        val pending = goAsync()
        app.appScope.launch {
            try {
                handle(app, tap)
                refresh(context, always = true)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(app: LumaNightApplication, tap: Tap) {
        val settings = app.settingsRepository.settingsFlow.first()
        val isOn = app.evaluateNow(settings).effectiveEnabled
        when (tap) {
            // Android stopped the app while the filter was on: bring it back instead of switching it off.
            Tap.FILTER -> if (isOn && !app.overlayManager.isFilterShowing) app.settingsChanged() else app.setFilterByHand(!isOn)
            Tap.AUTO -> app.setAutomatic(!settings.isAutomatic)
            Tap.EXTRA_DIM -> app.setExtraDim(!(isOn && settings.extraDimEnabled))
            Tap.BLACK -> app.showBlackScreen()
            Tap.OUTSIDE -> app.setOutside(!settings.isOutside(System.currentTimeMillis()))
            Tap.GENTLE, Tap.MEDIUM, Tap.STRONG -> {
                app.settingsRepository.setAutoLevel(AutoLevel.valueOf(tap.name))
                if (isOn) app.settingsChanged() else app.setFilterByHand(true)
            }
            Tap.TIMER -> if (settings.driftStartEpochMillis > 0L) {
                app.cancelSleepTimer()
            } else {
                app.startSleepTimer(QuickActionActivity.QUICK_TIMER_MINUTES)
            }
        }
    }

    private enum class Tap { FILTER, AUTO, EXTRA_DIM, BLACK, OUTSIDE, GENTLE, MEDIUM, STRONG, TIMER }

    private data class Shown(
        val allowed: Boolean,
        val filterOn: Boolean,
        val automatic: Boolean,
        val extraDim: Boolean,
        val outside: Boolean,
        val level: AutoLevel?,
        val timerMinutes: Int?,
        val status: String,
    )

    companion object {
        internal const val ON_ICON = 0xFF231A0C.toInt()
        private const val AMBER = 0xFFEBBC78.toInt()
        internal const val CREAM = 0xFFEFEBE4.toInt()

        /** Widths from which one more button fits. */
        private val WIDTHS = listOf(40f, 110f, 200f, 260f, 320f)
        private const val HEIGHT_FOR_LABELS = 76f
        private const val HEIGHT_FOR_MORE = 150f

        private var last: Shown? = null

        /** Called on every change of state. Cheap when nothing is different or no widget is placed. */
        fun refresh(context: Context, always: Boolean = false) {
            OutsideWidget.refresh(context, always)
            val app = context.applicationContext as LumaNightApplication
            val manager = AppWidgetManager.getInstance(app) ?: return // some TVs have no widgets at all
            val ids = runCatching { manager.getAppWidgetIds(ComponentName(app, NightWidget::class.java)) }.getOrNull()
            if (ids == null || ids.isEmpty()) return
            app.appScope.launch {
                val shown = read(app)
                if (!always && shown == last) return@launch
                last = shown
                ids.forEach { manager.updateAppWidget(it, views(app, shown, manager.getAppWidgetOptions(it))) }
            }
        }

        private suspend fun read(app: LumaNightApplication): Shown {
            val settings = app.settingsRepository.settingsFlow.first()
            val evaluation = app.evaluateNow(settings)
            val allowed = app.overlayManager.hasOverlayPermission()
            val isOn = allowed && evaluation.effectiveEnabled
            return Shown(
                allowed = allowed,
                filterOn = isOn,
                automatic = settings.isAutomatic,
                extraDim = isOn && settings.extraDimEnabled,
                outside = allowed && settings.isOutside(System.currentTimeMillis()),
                level = settings.chosenLevel.takeIf { isOn || settings.isAutomatic },
                timerMinutes = AutoSleepResolver.computeDriftRemainingMinutes(
                    System.currentTimeMillis(), settings.driftStartEpochMillis, settings.driftDurationMinutes,
                )?.takeIf { it > 0 },
                status = if (allowed) phoneStatus(app, settings, evaluation, isOn) else app.getString(R.string.widget_set_up),
            )
        }

        private fun views(context: Context, shown: Shown, options: Bundle): RemoteViews {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val heights = listOf(40f, HEIGHT_FOR_LABELS, HEIGHT_FOR_MORE)
                return RemoteViews(
                    WIDTHS.flatMap { w -> heights.map { h -> SizeF(w, h) } }.associateWith { build(context, shown, it.width, it.height) },
                )
            }
            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, WIDTHS.last().toInt())
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, HEIGHT_FOR_LABELS.toInt())
            return build(context, shown, width.toFloat(), height.toFloat())
        }

        private fun build(context: Context, shown: Shown, width: Float, height: Float): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_night)
            val columns = WIDTHS.count { width >= it }.coerceAtLeast(1)
            val labels = height >= HEIGHT_FOR_LABELS
            val more = height >= HEIGHT_FOR_MORE && columns >= 3

            fun button(index: Int, tap: Tap, @IdRes cell: Int, @IdRes icon: Int, @IdRes label: Int, name: Int, on: Boolean?) {
                views.setViewVisibility(cell, if (index < columns) View.VISIBLE else View.GONE)
                views.setViewVisibility(label, if (labels) View.VISIBLE else View.GONE)
                views.setInt(icon, "setBackgroundResource", if (on == true) R.drawable.widget_circle_on else R.drawable.widget_circle_off)
                views.setInt(icon, "setColorFilter", if (on == true) ON_ICON else CREAM)
                val state = when (on) { null -> ""; true -> ", on"; false -> ", off" }
                views.setContentDescription(cell, context.getString(name) + state)
                views.setOnClickPendingIntent(cell, onTap(context, tap, shown.allowed))
            }
            button(0, Tap.FILTER, R.id.widget_filter, R.id.widget_filter_icon, R.id.widget_filter_label, R.string.tile_label, shown.filterOn)
            button(1, Tap.AUTO, R.id.widget_auto, R.id.widget_auto_icon, R.id.widget_auto_label, R.string.tile_auto_label, shown.automatic)
            button(2, Tap.EXTRA_DIM, R.id.widget_extra, R.id.widget_extra_icon, R.id.widget_extra_label, R.string.tile_extra_dim_label, shown.extraDim)
            button(3, Tap.BLACK, R.id.widget_black, R.id.widget_black_icon, R.id.widget_black_label, R.string.tile_black_label, null)
            button(4, Tap.OUTSIDE, R.id.widget_outside, R.id.widget_outside_icon, R.id.widget_outside_label, R.string.tile_outside_label, shown.outside)

            views.setViewVisibility(R.id.widget_status, if (more) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_levels, if (more) View.VISIBLE else View.GONE)
            views.setTextViewText(R.id.widget_status, shown.status)
            fun pill(tap: Tap, @IdRes id: Int, on: Boolean) {
                views.setInt(id, "setBackgroundResource", if (on) R.drawable.widget_pill_on else R.drawable.widget_pill_off)
                views.setTextColor(id, if (on) AMBER else CREAM)
                views.setOnClickPendingIntent(id, onTap(context, tap, shown.allowed))
            }
            pill(Tap.GENTLE, R.id.widget_gentle, shown.level == AutoLevel.GENTLE)
            pill(Tap.MEDIUM, R.id.widget_medium, shown.level == AutoLevel.MEDIUM)
            pill(Tap.STRONG, R.id.widget_strong, shown.level == AutoLevel.STRONG)
            pill(Tap.TIMER, R.id.widget_timer, shown.timerMinutes != null)
            views.setTextViewText(R.id.widget_timer, shown.timerMinutes?.let { "$it left" } ?: context.getString(R.string.widget_timer))
            views.setContentDescription(
                R.id.widget_timer,
                shown.timerMinutes?.let { "Stop the sleep timer, $it minutes left" } ?: context.getString(R.string.shortcut_timer_long),
            )
            val openApp = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_status, openApp)
            return views
        }

        /** Without the overlay permission every button opens the app, which explains what is missing. */
        private fun onTap(context: Context, tap: Tap, allowed: Boolean): PendingIntent = if (allowed) {
            PendingIntent.getBroadcast(
                context, tap.ordinal, Intent(context, NightWidget::class.java).setAction(tap.name), PendingIntent.FLAG_IMMUTABLE,
            )
        } else {
            PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        }
    }
}

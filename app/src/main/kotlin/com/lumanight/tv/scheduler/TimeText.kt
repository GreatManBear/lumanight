package com.lumanight.tv.scheduler

import android.content.Context
import android.text.format.DateFormat
import com.lumanight.tv.model.AppSettings
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Calendar
import java.util.Locale

/** Formats minutes after midnight the way the device shows time (12 or 24 hours). */
fun formatTimeOfDay(context: Context, minutesOfDay: Int): String {
    val minutes = ScheduleCalculator.normalizeMinutes(minutesOfDay)
    val calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, minutes / 60)
        set(Calendar.MINUTE, minutes % 60)
    }
    return DateFormat.getTimeFormat(context).format(calendar.time)
}

/** "at 10:30 PM", or "Friday at 10:30 PM" when that is more than a day away. */
fun formatWhen(context: Context, time: ZonedDateTime, now: ZonedDateTime = ZonedDateTime.now()): String {
    val clock = "at ${formatTimeOfDay(context, time.hour * 60 + time.minute)}"
    if (!time.isAfter(now.plusDays(1))) return clock
    // The app is English only, so the day name is too.
    return "${time.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} $clock"
}

/** One line that says what the filter is doing and what happens next. */
fun nightStatus(
    context: Context,
    settings: AppSettings,
    evaluation: ScheduleEvaluation,
    now: ZonedDateTime = ZonedDateTime.now(),
): String {
    val isOn = evaluation.effectiveEnabled
    val next = evaluation.nextTransition?.let { formatWhen(context, it, now) }
    // The soft start comes before the hours in the schedule, so say so or the times seem not to match.
    val softly = !isOn && evaluation.nextTransition?.let {
        ScheduleCalculator.evaluateSchedule(it, settings).phase == SchedulePhase.EVENING
    } == true
    return when {
        !settings.isAutomatic -> if (isOn) "On until you turn it off" else "Off"
        evaluation.isOverridden && isOn -> "On now, switched on by hand"
        next == null -> if (isOn) "On now" else "No nights are picked in the schedule"
        evaluation.isOverridden -> "Off for now. Back $next"
        !isOn -> if (softly) "Ready. Starts softly $next" else "Ready. Starts $next"
        evaluation.phase == SchedulePhase.EVENING -> "On now, softly. Full strength $next"
        else -> "On now. Ends $next"
    }
}

/** The same for a phone, where the filter is also switched by hand or by the light in the room. */
fun phoneStatus(
    context: Context,
    settings: AppSettings,
    evaluation: ScheduleEvaluation,
    isOn: Boolean,
    now: ZonedDateTime = ZonedDateTime.now(),
): String {
    val next = evaluation.nextTransition?.let { formatWhen(context, it, now) }
    return when {
        isOn -> {
            val end = evaluation.nextTransition?.takeIf { settings.scheduleEnabled && !evaluation.isOverridden }
            if (end != null) "On until ${formatTimeOfDay(context, end.hour * 60 + end.minute)}" else "On"
        }
        evaluation.isPausedOutside -> "Waits until Outside mode ends"
        settings.darkRoomEnabled ->
            if (evaluation.isOverridden) "Off until the room has been bright" else "Turns on when the room is dark"
        settings.scheduleEnabled -> when {
            next == null -> "No nights are picked"
            evaluation.isOverridden -> "Off for now. Back $next"
            else -> "Turns on $next"
        }
        else -> "A softer, warmer screen in every app"
    }
}

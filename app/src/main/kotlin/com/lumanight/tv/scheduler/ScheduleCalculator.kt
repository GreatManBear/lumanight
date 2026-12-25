package com.lumanight.tv.scheduler

import com.lumanight.tv.model.AppSettings
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToInt

enum class SchedulePhase(val label: String) {
    DAY("Daytime (Off)"),
    EVENING("Evening Pre-Dim"),
    LATE_NIGHT("Late Night"),
}

data class ScheduleBoundaries(
    val dayStartMinutes: Int,
    val eveningStartMinutes: Int,
    val nightStartMinutes: Int,
)

/**
 * What the schedule asks for at one moment. The full levels are the goal; [fadeProgress] says how far the screen has
 * moved there from the "fade from" levels, and [wakeLevel] drops from 1 to 0 during the gentle wake-up.
 */
data class ScheduleEvaluation(
    val phase: SchedulePhase,
    val effectiveEnabled: Boolean,
    val fullDimPercent: Int,
    val fullWarmthPercent: Int,
    val fadeFromDimPercent: Int = 0,
    val fadeFromWarmthPercent: Int = 0,
    val fadeProgress: Float = 1f,
    val wakeLevel: Float = 1f,
    /** When the filter next turns on, steps up or turns off. Null when nothing is planned. */
    val nextTransition: ZonedDateTime? = null,
    /** True while a manual on/off is holding the schedule back. */
    val isOverridden: Boolean = false,
    /** The filter would be on, but Outside mode holds it back. */
    val isPausedOutside: Boolean = false,
) {
    val dimPercent: Int
        get() = if (effectiveEnabled) waking(fadedIn(fadeFromDimPercent, fullDimPercent)) else 0
    val warmthPercent: Int
        get() = if (effectiveEnabled) waking(fadedIn(fadeFromWarmthPercent, fullWarmthPercent)) else 0

    /** How much of the filter is there, 0 to 1. Side effects such as backlight and edge shading follow this. */
    val strength: Float
        get() = (if (fadeFromDimPercent > 0 || fadeFromWarmthPercent > 0) 1f else fadeProgress) * wakeLevel

    val isFading: Boolean get() = effectiveEnabled && (fadeProgress < 1f || wakeLevel < 1f)

    fun fadedIn(from: Int, to: Int): Int = (from + (to - from) * fadeProgress).roundToInt()

    fun waking(percent: Int): Int = (percent * wakeLevel).roundToInt()
}

data class ManualOverride(val on: Boolean, val untilEpochMillis: Long) {
    companion object {
        val NONE = ManualOverride(on = false, untilEpochMillis = 0L)
    }
}

/**
 * Pure scheduler. Works on real nights with dates (see [nightOf]), so nights can differ, be skipped, cross midnight
 * and survive clock changes.
 */
object ScheduleCalculator {
    private const val MINUTES_PER_DAY = 24 * 60
    private const val MILLIS_PER_MINUTE = 60_000L

    // Keeps the filter from blinking on when an override and the night end at the same moment.
    private const val OVERRIDE_SLACK_MINUTES = 5L

    // With skipped nights an override can last into the morning after next. Longer means the clock was changed.
    private const val MAX_OVERRIDE_MILLIS = 48 * 60 * MILLIS_PER_MINUTE

    // "Friday night from 12:30 AM" means early Saturday, not early Friday.
    private const val EARLY_HOURS_LIMIT_MINUTES = 5 * 60

    private val FULL_AFTER_SUNSET = 21 * 60 + 30..23 * 60

    private class Night(
        val enabled: Boolean,
        val start: ZonedDateTime,
        /** Later than [start] only when there is a softer evening stage first. */
        val fullStart: ZonedDateTime,
        val end: ZonedDateTime,
    ) {
        val hasEveningStage: Boolean get() = fullStart.isAfter(start)

        fun covers(now: ZonedDateTime): Boolean = enabled && !now.isBefore(start) && now.isBefore(end)
    }

    fun resolveBoundaries(
        settings: AppSettings,
        date: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): ScheduleBoundaries {
        if (!settings.useSolarSchedule) {
            return ScheduleBoundaries(
                dayStartMinutes = normalizeMinutes(settings.dayStartMinutes),
                eveningStartMinutes = normalizeMinutes(settings.eveningStartMinutes),
                nightStartMinutes = normalizeMinutes(settings.nightStartMinutes),
            )
        }

        val (sunset, sunrise) = SolarScheduleCalculator.sunTimes(date, zone)
        val offset = settings.solarSunsetOffsetMinutes.coerceIn(
            AppSettings.MIN_SOLAR_OFFSET_MINUTES,
            AppSettings.MAX_SOLAR_OFFSET_MINUTES,
        )
        val eveningStart = sunset + offset
        // Full strength on a TV also means less volume and the sleep sound, which nobody wants at 6 PM in December.
        // And a late summer sunset must not push it past bedtime.
        val nightStart = if (settings.isHandheld) {
            eveningStart
        } else {
            maxOf(eveningStart + 30, (eveningStart + 120).coerceIn(FULL_AFTER_SUNSET))
        }
        return ScheduleBoundaries(
            dayStartMinutes = normalizeMinutes(sunrise),
            eveningStartMinutes = normalizeMinutes(eveningStart),
            nightStartMinutes = normalizeMinutes(nightStart),
        )
    }

    fun evaluateSchedule(
        now: ZonedDateTime,
        settings: AppSettings,
        roomIsDark: Boolean = false,
    ): ScheduleEvaluation {
        val night = evaluateNight(now, settings, roomIsDark)
        // Nobody wants a dimmed screen in the sun. The filter waits until Outside mode is over.
        if (!night.effectiveEnabled || !settings.isOutside(now.toInstant().toEpochMilli())) return night
        return night.copy(effectiveEnabled = false, isPausedOutside = true)
    }

    private fun evaluateNight(now: ZonedDateTime, settings: AppSettings, roomIsDark: Boolean): ScheduleEvaluation {
        val natural = evaluateWithoutOverride(now, settings, roomIsDark)
        if (!hasActiveOverride(settings, now.toInstant().toEpochMilli())) return natural
        // A dark room, or an off switch in the daytime, already matches what was asked for. "On" under a schedule
        // keeps its full strength even after the schedule starts, so its fade-in can't brighten the screen.
        val alreadyMatches = settings.overrideOn == natural.effectiveEnabled
        if (alreadyMatches && (settings.darkRoomEnabled || !settings.overrideOn)) return natural
        val unfaded = natural.copy(
            phase = if (settings.overrideOn) SchedulePhase.LATE_NIGHT else SchedulePhase.DAY,
            effectiveEnabled = settings.overrideOn,
            fadeFromDimPercent = 0,
            fadeFromWarmthPercent = 0,
            fadeProgress = 1f,
            wakeLevel = 1f,
            isOverridden = true,
        )
        if (!settings.overrideOn) {
            return unfaded.copy(
                nextTransition = if (settings.scheduleEnabled) nextStart(nightsAround(now, settings), now) else null,
            )
        }
        val (dim, warmth) = nightTargets(settings)
        return unfaded.copy(fullDimPercent = dim, fullWarmthPercent = warmth)
    }

    /** Works out how long a manual on/off should hold so the nightly schedule survives it. */
    fun manualOverride(
        turnOn: Boolean,
        now: ZonedDateTime,
        settings: AppSettings,
        roomIsDark: Boolean = false,
    ): ManualOverride {
        val natural = evaluateWithoutOverride(now, settings, roomIsDark)
        if (natural.effectiveEnabled == turnOn) return ManualOverride.NONE
        if (settings.darkRoomEnabled) {
            // Ends as soon as the room agrees again (see NightFilterService); the time is only a safety limit.
            return ManualOverride(turnOn, now.plusHours(12).toInstant().toEpochMilli())
        }
        val nights = nightsAround(now, settings)
        val until = if (turnOn) {
            val tonight = nights.first { it.end.isAfter(now) }
            if (tonight.enabled) {
                // Hold through the schedule's own fade-in, otherwise the screen would jump back to bright first.
                tonight.fullStart.plusMinutes(settings.fadeDurationMinutes.toLong())
            } else {
                tonight.end // a night that is normally off: only until its morning
            }
        } else {
            nights.last { it.covers(now) }.end
        }
        return ManualOverride(turnOn, until.plusMinutes(OVERRIDE_SLACK_MINUTES).toInstant().toEpochMilli())
    }

    fun hasActiveOverride(settings: AppSettings, nowEpochMillis: Long): Boolean =
        settings.isAutomatic && settings.overrideUntilEpochMillis - nowEpochMillis in 1..MAX_OVERRIDE_MILLIS

    /** Dim and warmth of a scheduled night. */
    fun nightTargets(settings: AppSettings): Pair<Int, Int> {
        val (dim, warmth) = settings.levels
        return dim.coerceIn(0, AppSettings.MAX_DIM_PERCENT) to warmth.coerceIn(0, AppSettings.MAX_WARMTH_PERCENT)
    }

    /** Every night that could matter now: from two days back (still running) to the same weekday next week. */
    private fun nightsAround(now: ZonedDateTime, settings: AppSettings): List<Night> =
        (-2L..8L).map { nightOf(now.toLocalDate().plusDays(it), settings, now.zone) }.sortedBy { it.start }

    private fun nextStart(nights: List<Night>, now: ZonedDateTime): ZonedDateTime? =
        nights.firstOrNull { it.enabled && it.start.isAfter(now) }?.start

    private fun nightOf(date: LocalDate, settings: AppSettings, zone: ZoneId): Night {
        val enabled: Boolean
        val eveningStart: Int
        val nightStart: Int
        val end: Int
        if (settings.useSolarSchedule) {
            val today = resolveBoundaries(settings, date, zone)
            enabled = true
            eveningStart = today.eveningStartMinutes
            nightStart = today.nightStartMinutes
            end = resolveBoundaries(settings, date.plusDays(1), zone).dayStartMinutes
        } else {
            val plan = settings.nightPlan(date.dayOfWeek)
            enabled = plan.enabled
            nightStart = normalizeMinutes(plan.startMinutes)
            end = normalizeMinutes(plan.endMinutes)
            // The evening stage keeps its head start on nights that begin at another time.
            eveningStart = normalizeMinutes(nightStart - eveningLeadMinutes(settings))
        }

        val dayToNight = minutesSince(nightStart, end)
        val hasEveningStage = settings.eveningStageEnabled &&
            minutesSince(eveningStart, end) in 1 until dayToNight
        val firstStart = if (hasEveningStage) eveningStart else nightStart
        val startDate = if (firstStart < EARLY_HOURS_LIMIT_MINUTES) date.plusDays(1) else date

        val startsAt = startDate.atStartOfDay().plusMinutes(firstStart.toLong())
        val fullAt = startsAt.plusMinutes(minutesSince(nightStart, firstStart).toLong())
        val length = minutesSince(end, nightStart).let { if (it == 0) MINUTES_PER_DAY else it }
        return Night(
            enabled = enabled,
            start = startsAt.atZone(zone),
            fullStart = fullAt.atZone(zone),
            end = fullAt.plusMinutes(length.toLong()).atZone(zone),
        )
    }

    /** How long before the full night the softer evening stage begins. */
    fun eveningLeadMinutes(settings: AppSettings): Int =
        minutesSince(settings.nightStartMinutes, settings.eveningStartMinutes)

    private fun evaluateWithoutOverride(
        now: ZonedDateTime,
        settings: AppSettings,
        roomIsDark: Boolean,
    ): ScheduleEvaluation {
        val (nightDim, nightWarmth) = nightTargets(settings)
        if (settings.darkRoomEnabled) {
            return ScheduleEvaluation(
                phase = if (roomIsDark) SchedulePhase.LATE_NIGHT else SchedulePhase.DAY,
                effectiveEnabled = roomIsDark,
                fullDimPercent = nightDim,
                fullWarmthPercent = nightWarmth,
            )
        }
        if (!settings.scheduleEnabled) {
            return ScheduleEvaluation(
                phase = if (settings.filterEnabled) SchedulePhase.LATE_NIGHT else SchedulePhase.DAY,
                effectiveEnabled = settings.filterEnabled,
                fullDimPercent = nightDim,
                fullWarmthPercent = nightWarmth,
            )
        }

        val nights = nightsAround(now, settings)
        val tonight = nights.lastOrNull { it.covers(now) } ?: return ScheduleEvaluation(
            phase = SchedulePhase.DAY,
            effectiveEnabled = false,
            fullDimPercent = nightDim,
            fullWarmthPercent = nightWarmth,
            nextTransition = nextStart(nights, now),
        )
        // No wake-up when another night takes over before this one ends (such as an all-day schedule).
        val runsIntoNext = nights.any { it.enabled && it.start.isAfter(tonight.start) && !it.start.isAfter(tonight.end) }
        val wakeLevel = if (settings.wakeFadeMinutes > 0 && !runsIntoNext) {
            (minutesBetween(now, tonight.end) / settings.wakeFadeMinutes).coerceIn(0f, 1f)
        } else {
            1f
        }
        // Half as strong, so the evening is always softer than the night that follows it.
        val eveningDim = nightDim / 2
        val eveningWarmth = nightWarmth / 2
        if (now.isBefore(tonight.fullStart)) {
            return ScheduleEvaluation(
                phase = SchedulePhase.EVENING,
                effectiveEnabled = true,
                fullDimPercent = eveningDim,
                fullWarmthPercent = eveningWarmth,
                fadeProgress = fadeProgress(tonight.start, now, settings.fadeDurationMinutes),
                wakeLevel = wakeLevel,
                nextTransition = tonight.fullStart,
            )
        }
        return ScheduleEvaluation(
            phase = SchedulePhase.LATE_NIGHT,
            effectiveEnabled = true,
            fullDimPercent = nightDim,
            fullWarmthPercent = nightWarmth,
            fadeFromDimPercent = if (tonight.hasEveningStage) eveningDim else 0,
            fadeFromWarmthPercent = if (tonight.hasEveningStage) eveningWarmth else 0,
            fadeProgress = fadeProgress(tonight.fullStart, now, settings.fadeDurationMinutes),
            wakeLevel = wakeLevel,
            nextTransition = tonight.end,
        )
    }

    /** From when to when the night runs that is going on, or else the next one. Null when none is planned. */
    fun shownNight(now: ZonedDateTime, settings: AppSettings): Pair<ZonedDateTime, ZonedDateTime>? {
        if (!settings.scheduleEnabled) return null
        val nights = nightsAround(now, settings).filter { it.enabled }
        return (nights.lastOrNull { it.covers(now) } ?: nights.firstOrNull { it.start.isAfter(now) })?.let { it.start to it.end }
    }

    /** The first morning after a sleep timer ran out. From then on its extra dimming is no longer wanted. */
    fun morningAfterTimer(settings: AppSettings, zone: ZoneId): ZonedDateTime {
        val ended = Instant.ofEpochMilli(settings.driftStartEpochMillis + settings.driftDurationMinutes * MILLIS_PER_MINUTE)
            .atZone(zone)
        val morning = resolveBoundaries(settings, ended.toLocalDate(), zone).dayStartMinutes.toLong()
        val today = ended.toLocalDate().atStartOfDay().plusMinutes(morning).atZone(zone)
        return if (today.isAfter(ended)) today else today.plusDays(1)
    }

    /** When to look again. Null when no night is planned at all. */
    fun nextAlarmTriggerTime(
        now: ZonedDateTime,
        settings: AppSettings,
    ): ZonedDateTime? {
        if (evaluateSchedule(now, settings).isFading) {
            return now.plusMinutes(1).withSecond(0).withNano(0)
        }
        val times = nightsAround(now, settings).filter { it.enabled }.flatMap { night ->
            listOf(
                night.start,
                night.fullStart,
                night.end.minusMinutes(settings.wakeFadeMinutes.toLong()),
                night.end,
            )
        }.toMutableList()
        if (hasActiveOverride(settings, now.toInstant().toEpochMilli())) {
            times += Instant.ofEpochMilli(settings.overrideUntilEpochMillis).atZone(now.zone)
        }
        return times.filter { it.isAfter(now) }.minByOrNull { it.toInstant() }
    }

    fun normalizeMinutes(minutesOfDay: Int): Int =
        ((minutesOfDay % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY

    private fun minutesSince(nowMinutes: Int, startMinutes: Int): Int = normalizeMinutes(nowMinutes - startMinutes)

    private fun minutesBetween(from: ZonedDateTime, to: ZonedDateTime): Float =
        Duration.between(from, to).toMillis() / MILLIS_PER_MINUTE.toFloat()

    private fun fadeProgress(start: ZonedDateTime, now: ZonedDateTime, fadeDurationMinutes: Int): Float =
        if (fadeDurationMinutes <= 0) 1f else (minutesBetween(start, now) / fadeDurationMinutes).coerceIn(0f, 1f)
}

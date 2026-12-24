package com.lumanight.tv.scheduler

import com.lumanight.tv.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ScheduleCalculatorTest {

    private fun scheduledSettings(
        eveningEnabled: Boolean = true,
        fadeMinutes: Int = 15,
    ) = AppSettings(
        scheduleEnabled = true,
        eveningStageEnabled = eveningEnabled,
        eveningStartMinutes = 20 * 60,        // 8:00 PM
        nightStartMinutes = 22 * 60 + 30,    // 10:30 PM
        dayStartMinutes = 7 * 60,            // 7:00 AM
        autoModeEnabled = false,
        dimPercent = 50,
        warmthPercent = 60,
        fadeDurationMinutes = fadeMinutes,
    )

    private val zone = ZoneId.of("America/New_York")

    private fun at(hour: Int, minute: Int): ZonedDateTime =
        ZonedDateTime.of(LocalDate.of(2026, 11, 17), LocalTime.of(hour, minute), zone)

    @Test
    fun daytimeHours_evaluateAsDayAndDisabled() {
        val eval = ScheduleCalculator.evaluateSchedule(at(13, 0), scheduledSettings())
        assertEquals(SchedulePhase.DAY, eval.phase)
        assertFalse(eval.effectiveEnabled)
        assertEquals(0, eval.dimPercent)
        assertEquals(0, eval.warmthPercent)
    }

    @Test
    fun eveningWindow_evaluatesAsEveningPreDim() {
        val eval = ScheduleCalculator.evaluateSchedule(at(21, 0), scheduledSettings())
        assertEquals(SchedulePhase.EVENING, eval.phase)
        assertTrue(eval.effectiveEnabled)
        assertEquals(50 / 2, eval.dimPercent)
        assertEquals(60 / 2, eval.warmthPercent)
    }

    @Test
    fun lateNightAcrossMidnight_staysActiveAfterMidnight() {
        val settings = scheduledSettings(fadeMinutes = 0)
        val beforeMidnight = ScheduleCalculator.evaluateSchedule(at(23, 15), settings)
        val afterMidnight = ScheduleCalculator.evaluateSchedule(at(1, 15), settings)

        assertEquals(SchedulePhase.LATE_NIGHT, beforeMidnight.phase)
        assertEquals(SchedulePhase.LATE_NIGHT, afterMidnight.phase)
        assertTrue(afterMidnight.effectiveEnabled)
        assertEquals(50, afterMidnight.dimPercent)
        assertEquals(60, afterMidnight.warmthPercent)
    }

    @Test
    fun singleStageSchedule_skipsEveningPhase() {
        val settings = scheduledSettings(eveningEnabled = false, fadeMinutes = 0)
        val atNinePm = ScheduleCalculator.evaluateSchedule(at(21, 0), settings)
        assertEquals(SchedulePhase.DAY, atNinePm.phase)
        assertFalse(atNinePm.effectiveEnabled)

        val atElevenPm = ScheduleCalculator.evaluateSchedule(at(23, 0), settings)
        assertEquals(SchedulePhase.LATE_NIGHT, atElevenPm.phase)
        assertTrue(atElevenPm.effectiveEnabled)
    }

    @Test
    fun gradualFade_interpolatesProgressMidway() {
        val settings = scheduledSettings(eveningEnabled = true, fadeMinutes = 20)
        val atEveningStartPlus10 = ScheduleCalculator.evaluateSchedule(at(20, 10), settings)
        assertEquals(SchedulePhase.EVENING, atEveningStartPlus10.phase)
        assertEquals(0.5f, atEveningStartPlus10.fadeProgress, 0.01f)
        assertTrue(atEveningStartPlus10.dimPercent in 12..13)
    }

    @Test
    fun nextAlarmTriggerTime_returnsMinuteStepDuringFadeAndBoundaryAfterFade() {
        val settings = scheduledSettings(eveningEnabled = true, fadeMinutes = 15)

        val duringFade = ZonedDateTime.of(LocalDate.of(2026, 11, 17), LocalTime.of(20, 5, 20), zone)
        val fadeTrigger = ScheduleCalculator.nextAlarmTriggerTime(duringFade, settings)!!
        assertEquals(LocalTime.of(20, 6, 0), fadeTrigger.toLocalTime())

        val afterFade = ZonedDateTime.of(LocalDate.of(2026, 11, 17), LocalTime.of(20, 30, 0), zone)
        val boundaryTrigger = ScheduleCalculator.nextAlarmTriggerTime(afterFade, settings)!!
        assertEquals(LocalTime.of(22, 30, 0), boundaryTrigger.toLocalTime())

        val pastNightBeforeDay = ZonedDateTime.of(LocalDate.of(2026, 11, 17), LocalTime.of(23, 0, 0), zone)
        val morningTrigger = ScheduleCalculator.nextAlarmTriggerTime(pastNightBeforeDay, settings)!!
        assertEquals(LocalDate.of(2026, 11, 18), morningTrigger.toLocalDate())
        assertEquals(LocalTime.of(7, 0, 0), morningTrigger.toLocalTime())
    }

    @Test
    fun shownNight_isTheOneGoingOnOrElseTheNextOne() {
        val settings = AppSettings(
            scheduleEnabled = true, eveningStageEnabled = false, nightStartMinutes = 22 * 60, dayStartMinutes = 7 * 60,
        )
        fun night(now: ZonedDateTime) = ScheduleCalculator.shownNight(now, settings)!!
        assertEquals(at(22, 0) to at(7, 0).plusDays(1), night(at(13, 0)))
        assertEquals(at(22, 0) to at(7, 0).plusDays(1), night(at(23, 0)))
        assertEquals(at(22, 0).minusDays(1) to at(7, 0), night(at(3, 0)))
        assertEquals(null, ScheduleCalculator.shownNight(at(13, 0), settings.copy(scheduleEnabled = false)))
    }
}

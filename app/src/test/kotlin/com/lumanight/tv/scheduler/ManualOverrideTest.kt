package com.lumanight.tv.scheduler

import com.lumanight.tv.capabilities.RoomLight
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.NightPlan
import com.lumanight.tv.model.ScheduleRepeat
import com.lumanight.tv.model.isWeekendNight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ManualOverrideTest {

    private val zone = ZoneId.of("America/New_York")
    private val phone = AppSettings.handheldDefaults().copy(scheduleEnabled = true) // 10:30 PM to 7:00 AM
    private val tv = AppSettings(scheduleEnabled = true) // evening stage from 8:00 PM

    private fun at(day: Int, hour: Int, minute: Int = 0): ZonedDateTime =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone)

    private fun evaluate(settings: AppSettings, now: ZonedDateTime, dark: Boolean = false) =
        ScheduleCalculator.evaluateSchedule(now, settings, dark)

    private fun AppSettings.switchedByHand(on: Boolean, now: ZonedDateTime, dark: Boolean = false): AppSettings {
        val override = ScheduleCalculator.manualOverride(on, now, this, dark)
        return copy(overrideOn = override.on, overrideUntilEpochMillis = override.untilEpochMillis)
    }

    @Test
    fun offTonight_staysOffUntilMorning_andComesBackTomorrow() {
        val settings = phone.switchedByHand(on = false, now = at(10, 23))
        assertTrue(settings.scheduleEnabled)
        for (now in listOf(at(10, 23, 1), at(11, 2), at(11, 6, 59), at(11, 7, 1), at(11, 12))) {
            assertFalse("should be off at $now", evaluate(settings, now).effectiveEnabled)
        }
        assertTrue(evaluate(settings, at(11, 23)).effectiveEnabled)
    }

    @Test
    fun offTonight_saysWhenItComesBack() {
        val evaluation = evaluate(phone.switchedByHand(on = false, now = at(10, 23)), at(10, 23, 1))
        assertTrue(evaluation.isOverridden)
        assertEquals(at(11, 22, 30), evaluation.nextTransition)
    }

    @Test
    fun onInTheDaytime_neverDropsWhenTheScheduleStarts() {
        val settings = phone.switchedByHand(on = true, now = at(10, 15))
        var now = at(10, 15)
        while (now.isBefore(at(11, 6, 59))) {
            assertEquals("level changed at $now", phone.customDimPercent, evaluate(settings, now).dimPercent)
            now = now.plusMinutes(1)
        }
        assertFalse(evaluate(settings, at(11, 8)).effectiveEnabled)
    }

    @Test
    fun offWhenTomorrowIsSkipped_saysTheRightDay() {
        // 10 December 2026 is a Thursday. Friday and Saturday nights are off.
        val settings = weeknightsOnly().switchedByHand(on = false, now = at(10, 23))
        val evaluation = evaluate(settings, at(10, 23, 1))
        assertFalse(evaluation.effectiveEnabled)
        assertEquals(at(13, 22, 30), evaluation.nextTransition)
        assertTrue(evaluate(settings, at(13, 23)).effectiveEnabled)
    }

    @Test
    fun onDuringASkippedNight_endsThatMorning() {
        for (start in listOf(at(11, 12), at(11, 21), at(12, 2))) {
            val settings = weeknightsOnly().switchedByHand(on = true, now = start)
            assertTrue(evaluate(settings, start.plusMinutes(1)).effectiveEnabled)
            assertTrue(evaluate(settings, at(12, 6, 59)).effectiveEnabled)
            assertFalse("still on after $start", evaluate(settings, at(12, 7, 10)).effectiveEnabled)
        }
    }

    private fun weeknightsOnly() = phone.copy(
        scheduleRepeatId = ScheduleRepeat.PICK_NIGHTS.id,
        nightPicks = DayOfWeek.entries.map { NightPlan(!it.isWeekendNight, 22 * 60 + 30, 7 * 60) },
    )

    @Test
    fun switchingBack_clearsTheOverride() {
        assertEquals(ManualOverride.NONE, ScheduleCalculator.manualOverride(true, at(10, 23), phone))
        assertEquals(ManualOverride.NONE, ScheduleCalculator.manualOverride(false, at(10, 15), phone))
    }

    @Test
    fun tvOffDuringEveningStage_coversTheWholeNight() {
        val settings = tv.switchedByHand(on = false, now = at(10, 21))
        assertFalse(evaluate(settings, at(10, 23)).effectiveEnabled)
        assertFalse(evaluate(settings, at(11, 3)).effectiveEnabled)
        assertTrue(evaluate(settings, at(11, 21)).effectiveEnabled)
    }

    @Test
    fun sunriseShiftOvernight_doesNotBlinkTheFilterOn() {
        val solar = phone.copy(useSolarSchedule = true)
        for (day in listOf(1, 10, 20)) {
            val settings = solar.switchedByHand(on = false, now = at(day, 23))
            var now = at(day + 1, 4)
            while (now.isBefore(at(day + 1, 12))) {
                assertFalse("blinked on at $now", evaluate(settings, now).effectiveEnabled)
                now = now.plusMinutes(1)
            }
        }
    }

    @Test
    fun overrideFarInTheFuture_isIgnoredAfterAClockChange() {
        val settings = phone.copy(overrideOn = false, overrideUntilEpochMillis = at(20, 7).toInstant().toEpochMilli())
        assertTrue(evaluate(settings, at(10, 23)).effectiveEnabled)
    }

    @Test
    fun overrideWithoutAnAutomaticMode_doesNothing() {
        val settings = AppSettings.handheldDefaults().copy(
            filterEnabled = true, overrideOn = false, overrideUntilEpochMillis = at(11, 7).toInstant().toEpochMilli(),
        )
        assertTrue(evaluate(settings, at(10, 23)).effectiveEnabled)
    }

    @Test
    fun darkRoom_followsTheLight_andManualSwitchWins() {
        val auto = AppSettings.handheldDefaults().copy(darkRoomEnabled = true)
        assertFalse(evaluate(auto, at(10, 15), dark = false).effectiveEnabled)
        assertTrue(evaluate(auto, at(10, 15), dark = true).effectiveEnabled)

        val off = auto.switchedByHand(on = false, now = at(10, 15), dark = true)
        assertFalse(evaluate(off, at(10, 16), dark = true).effectiveEnabled)
        assertFalse("bright room agrees, so the override can end", evaluate(off, at(10, 16), dark = false).isOverridden)
    }

    @Test
    fun roomLight_doesNotFlickerBetweenTheLimits() {
        assertTrue(RoomLight.isDark(2f, currentlyDark = false))
        assertFalse(RoomLight.isDark(15f, currentlyDark = false))
        assertTrue(RoomLight.isDark(15f, currentlyDark = true))
        assertFalse(RoomLight.isDark(60f, currentlyDark = true))
    }
}

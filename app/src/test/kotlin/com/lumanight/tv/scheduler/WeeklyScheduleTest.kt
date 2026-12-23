package com.lumanight.tv.scheduler

import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.NightPicks
import com.lumanight.tv.model.NightPlan
import com.lumanight.tv.model.SavedLook
import com.lumanight.tv.model.SavedLooks
import com.lumanight.tv.model.ScheduleRepeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** In December 2026 the 7th is a Monday, the 11th a Friday and the 13th a Sunday. */
class WeeklyScheduleTest {

    private val zone = ZoneId.of("America/New_York")
    private val phone = AppSettings.handheldDefaults().copy(
        scheduleEnabled = true, nightStartMinutes = 22 * 60, dayStartMinutes = 6 * 60, fadeDurationMinutes = 0,
    )

    private fun at(day: Int, hour: Int, minute: Int = 0, month: Int = 12): ZonedDateTime =
        LocalDateTime.of(2026, month, day, hour, minute).atZone(zone)

    private fun evaluate(settings: AppSettings, now: ZonedDateTime) = ScheduleCalculator.evaluateSchedule(now, settings)
    private fun on(settings: AppSettings, now: ZonedDateTime) = evaluate(settings, now).effectiveEnabled

    private fun picks(change: (DayOfWeek) -> NightPlan) = phone.copy(
        scheduleRepeatId = ScheduleRepeat.PICK_NIGHTS.id, nightPicks = DayOfWeek.entries.map(change),
    )

    private val weekend = phone.copy(
        scheduleRepeatId = ScheduleRepeat.WEEKDAYS_AND_WEEKEND.id,
        weekendStartMinutes = 23 * 60 + 30, weekendEndMinutes = 9 * 60,
    )

    @Test
    fun weekendHours_applyToFridayAndSaturdayNights() {
        assertTrue(on(weekend, at(10, 22, 30)))   // Thursday
        assertFalse(on(weekend, at(11, 7)))       // Friday morning still ends early
        assertFalse(on(weekend, at(11, 22, 30)))  // Friday starts later
        assertTrue(on(weekend, at(12, 8)))        // Saturday morning ends later
        assertTrue(on(weekend, at(13, 8)))        // Sunday morning too
        assertTrue(on(weekend, at(13, 22, 30)))   // Sunday night is a weekday night
        assertFalse(on(weekend, at(14, 7)))       // Monday morning
    }

    @Test
    fun skippedNight_staysOffPastMidnight_andTheNightBeforeStillFinishes() {
        val settings = picks { NightPlan(it != DayOfWeek.FRIDAY, 22 * 60, 6 * 60) }
        assertTrue(on(settings, at(11, 5)))   // Thursday's night, on Friday morning
        assertFalse(on(settings, at(11, 23)))
        assertFalse(on(settings, at(12, 5)))  // Friday's night, on Saturday morning
        assertTrue(on(settings, at(12, 23)))
        assertEquals(at(12, 22), evaluate(settings, at(11, 12)).nextTransition)
        assertEquals(at(12, 22), ScheduleCalculator.nextAlarmTriggerTime(at(11, 12), settings))
    }

    @Test
    fun oneNightAWeek_isFoundFromAnyDay() {
        val settings = picks { NightPlan(it == DayOfWeek.WEDNESDAY, 22 * 60, 6 * 60) }
        for (day in 10..15) assertEquals(at(16, 22), evaluate(settings, at(day, 12)).nextTransition)
        assertEquals(at(23, 22), evaluate(settings, at(17, 12)).nextTransition)
    }

    @Test
    fun noNights_staysOffAndSetsNoAlarm() {
        val settings = picks { NightPlan(false, 22 * 60, 6 * 60) }
        for (hour in 0..23) assertFalse(on(settings, at(11, hour)))
        assertNull(evaluate(settings, at(11, 12)).nextTransition)
        assertNull(ScheduleCalculator.nextAlarmTriggerTime(at(11, 12), settings))
        // The main switch still works.
        assertTrue(ScheduleCalculator.manualOverride(true, at(11, 21), settings).on)
    }

    @Test
    fun startAfterMidnight_belongsToTheEveningBefore() {
        val settings = picks { NightPlan(it == DayOfWeek.FRIDAY, 30, 8 * 60) }
        assertFalse(on(settings, at(11, 1)))
        assertTrue(on(settings, at(12, 1)))
        assertFalse(on(settings, at(13, 1)))
    }

    @Test
    fun longNight_endsWhenTheNextOneStarts() {
        val settings = picks { NightPlan(true, 22 * 60, if (it == DayOfWeek.FRIDAY) 21 * 60 + 59 else 6 * 60) }
        assertTrue(on(settings, at(12, 20)))
        assertFalse(on(settings, at(13, 7)))
    }

    @Test
    fun sameStartAndEnd_meansAllDay() {
        val settings = phone.copy(nightStartMinutes = 8 * 60, dayStartMinutes = 8 * 60, wakeFadeMinutes = 30)
        for (hour in 0..23) assertEquals(phone.dimPercent, evaluate(settings, at(11, hour, 45)).dimPercent)
    }

    @Test
    fun eveningStage_keepsItsHeadStartOnLaterNights() {
        val tv = AppSettings(
            scheduleEnabled = true, fadeDurationMinutes = 0, // 8:00 PM soft, 10:30 PM full
            scheduleRepeatId = ScheduleRepeat.WEEKDAYS_AND_WEEKEND.id,
            weekendStartMinutes = 0, weekendEndMinutes = 9 * 60,
        )
        assertEquals(SchedulePhase.EVENING, evaluate(tv, at(10, 20, 30)).phase)
        assertEquals(SchedulePhase.DAY, evaluate(tv, at(11, 20, 30)).phase)
        assertEquals(SchedulePhase.EVENING, evaluate(tv, at(11, 22)).phase)
        assertEquals(SchedulePhase.LATE_NIGHT, evaluate(tv, at(12, 0, 30)).phase)
        assertEquals(SchedulePhase.DAY, evaluate(tv, at(12, 9)).phase)
    }

    @Test
    fun wakeUp_clearsSlowlyAndAlarmsFollowIt() {
        val settings = phone.copy(wakeFadeMinutes = 30, dimPercent = 60)
        assertEquals(60, evaluate(settings, at(11, 5, 29)).dimPercent)
        assertEquals(30, evaluate(settings, at(11, 5, 45)).dimPercent)
        assertEquals(2, evaluate(settings, at(11, 5, 59)).dimPercent)
        assertFalse(on(settings, at(11, 6)))
        assertEquals(at(11, 5, 30), ScheduleCalculator.nextAlarmTriggerTime(at(11, 2), settings))
        assertEquals(at(11, 5, 46), ScheduleCalculator.nextAlarmTriggerTime(at(11, 5, 45), settings))
    }

    @Test
    fun clockChanges_keepTheWallClockTimes() {
        // Clocks go back on 1 November and forward on 8 March 2026.
        assertTrue(on(phone, at(1, 5, 59, month = 11)))
        assertFalse(on(phone, at(1, 6, 0, month = 11)))
        assertTrue(on(phone, at(8, 5, 59, month = 3)))
        assertFalse(on(phone, at(8, 6, 0, month = 3)))
    }

    @Test
    fun everyNight_isTheSameOnAllDays() {
        for (day in 7..20) {
            assertFalse(on(phone, at(day, 21, 59)))
            assertTrue(on(phone, at(day, 22)))
            assertTrue(on(phone, at(day, 5, 59)))
            assertFalse(on(phone, at(day, 6)))
        }
    }

    @Test
    fun storedNights_surviveARoundTrip_andBadDataIsIgnored() {
        val nights = DayOfWeek.entries.map { NightPlan(it.value % 2 == 0, 1200 + it.value, 400 + it.value) }
        assertEquals(nights, NightPicks.decode(NightPicks.encode(nights)))
        for (bad in listOf(null, "", "1,2,3", "x", "1,9999,1;".repeat(7).dropLast(1))) assertNull(NightPicks.decode(bad))
    }

    @Test
    fun savedLooks_surviveARoundTrip_andOddNames() {
        val looks = listOf(SavedLook("Movie | night", 45, 60), SavedLook("日本", 0, 100))
        assertEquals(looks, SavedLooks.decode(SavedLooks.encode(looks)))
        assertEquals("a b", SavedLooks.cleanName("  a \n b "))
        assertEquals("My look 2", SavedLooks.nextName(listOf(SavedLook("My look 1", 1, 1))))
        assertTrue(SavedLooks.decode("broken\n1|2").isEmpty())
        // Saved by 1.4.0 with a color.
        assertEquals(listOf(SavedLook("Old", 45, 0), SavedLook("Red", 60, 90)), SavedLooks.decode("45|80|neutral_dim|Old\n60|90|deep_sleep_red|Red"))
    }
}

package com.lumanight.tv.capabilities

import com.lumanight.tv.engine.AutoSleepResolver
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.scheduler.ScheduleCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class OutsideTest {
    private val tracker = OutsideTracker()

    @Test
    fun fullSun_countsOnlyWhenItLasts_andSurvivesAShortShadow() {
        assertFalse(tracker.onLight(40_000f, 0).fullSun)
        assertTrue(tracker.isWaiting)
        assertTrue(tracker.onLight(40_000f, 2_000).fullSun)
        assertTrue(tracker.onLight(3_000f, 3_000).fullSun)
        assertTrue(tracker.onLight(40_000f, 7_000).fullSun)
        assertTrue(tracker.onLight(7_000f, 60_000).fullSun) // between the two limits nothing changes
        assertTrue(tracker.onLight(3_000f, 61_000).fullSun)
        assertFalse(tracker.onLight(3_000f, 66_000).fullSun)
    }

    @Test
    fun backInside_endsAfterHalfAMinute() {
        tracker.onLight(20_000f, 0)
        assertFalse(tracker.onLight(200f, 10_000).wentInside)
        assertFalse(tracker.onLight(200f, 39_000).wentInside)
        assertTrue(tracker.onLight(200f, 40_000).wentInside)
    }

    @Test
    fun switchedOnIndoors_staysOn() {
        tracker.onLight(300f, 0)
        assertFalse(tracker.onLight(300f, 600_000).wentInside)
        assertFalse(tracker.isWaiting)
    }

    @Test
    fun pocket_startsTheCountAgain() {
        tracker.onLight(20_000f, 0)
        tracker.onLight(5f, 1_000)
        tracker.forgetPending()
        assertFalse(tracker.onLight(5f, 100_000).wentInside)
        assertTrue(tracker.onLight(5f, 130_000).wentInside)
    }

    @Test
    fun outside_holdsTheFilterBack_andEndsByItself() {
        val now = ZonedDateTime.of(2026, 7, 1, 12, 0, 0, 0, ZoneId.of("UTC"))
        val millis = now.toInstant().toEpochMilli()
        val settings = AppSettings.handheldDefaults().copy(filterEnabled = true, outsideUntilEpochMillis = millis + 30 * 60_000L)
        assertEquals(30, settings.outsideMinutesLeft(millis))
        val during = ScheduleCalculator.evaluateSchedule(now, settings)
        assertFalse(during.effectiveEnabled)
        assertTrue(during.isPausedOutside)
        assertFalse(AutoSleepResolver.resolveEffectiveState(settings, during, millis).isFilterActive)
        val after = ScheduleCalculator.evaluateSchedule(now.plusMinutes(30), settings)
        assertTrue(after.effectiveEnabled)
        assertFalse(after.isPausedOutside)
        // A clock that was set back must not keep it on for hours.
        assertFalse(settings.isOutside(millis - 5 * 60 * 60_000L))
        assertFalse(ScheduleCalculator.evaluateSchedule(now, settings.copy(filterEnabled = false)).isPausedOutside)
    }
}

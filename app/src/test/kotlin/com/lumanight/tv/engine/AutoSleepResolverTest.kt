package com.lumanight.tv.engine

import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.AutoLevel
import com.lumanight.tv.model.DriftEndAction
import com.lumanight.tv.model.SleepNoiseMode
import com.lumanight.tv.scheduler.ScheduleCalculator
import com.lumanight.tv.scheduler.ScheduleEvaluation
import com.lumanight.tv.scheduler.SchedulePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class AutoSleepResolverTest {

    private fun lateNightScheduleEval(active: Boolean = true) = ScheduleEvaluation(
        phase = if (active) SchedulePhase.LATE_NIGHT else SchedulePhase.DAY,
        effectiveEnabled = active,
        fullDimPercent = 60,
        fullWarmthPercent = 65,
    )

    private fun resolveAt(settings: AppSettings, hour: Int, minute: Int): ResolvedNightState {
        val now = ZonedDateTime.of(2026, 12, 21, hour, minute, 0, 0, ZoneId.of("America/New_York"))
        return AutoSleepResolver.resolveEffectiveState(
            settings, ScheduleCalculator.evaluateSchedule(now, settings), now.toInstant().toEpochMilli(),
        )
    }

    @Test
    fun autoLevels_fadeSmoothlyThroughTheWholeNight() {
        for (level in AutoLevel.entries) {
            val settings = AppSettings(
                scheduleEnabled = true, autoLevelId = level.id, fadeDurationMinutes = 15, wakeFadeMinutes = 30,
            )
            fun check(minutes: IntRange, direction: Int) {
                var last = resolveAt(settings, minutes.first / 60, minutes.first % 60)
                for (m in minutes) {
                    val state = resolveAt(settings, m / 60, m % 60)
                    val dimStep = (state.dimPercent - last.dimPercent) * direction
                    val warmthStep = (state.warmthPercent - last.warmthPercent) * direction
                    assertTrue("$level dim ${last.dimPercent}->${state.dimPercent} at $m", dimStep in 0..5)
                    assertTrue("$level warmth ${last.warmthPercent}->${state.warmthPercent} at $m", warmthStep in 0..7)
                    last = state
                }
            }
            check(20 * 60..23 * 60, direction = 1)
            check(6 * 60..6 * 60 + 59, direction = -1)
            val lastMinute = resolveAt(settings, 6, 59)
            assertTrue(lastMinute.dimPercent <= 3 && lastMinute.warmthPercent <= 3)
        }
    }

    @Test
    fun finishedTimer_stillClearsDuringTheWakeUp() {
        val start = ZonedDateTime.of(2026, 12, 21, 1, 0, 0, 0, ZoneId.of("America/New_York")).toInstant().toEpochMilli()
        val settings = AppSettings(
            scheduleEnabled = true, wakeFadeMinutes = 30, driftDurationMinutes = 60, driftStartEpochMillis = start,
        )
        assertTrue(resolveAt(settings, 6, 59).dimPercent <= 3)
    }

    private fun resolveOn(
        settings: AppSettings,
        now: Long = 1_000_000L,
    ) = AutoSleepResolver.resolveEffectiveState(settings.copy(filterEnabled = true), lateNightScheduleEval(false), now)

    @Test
    fun autoLevels_getStrongerInOrder() {
        val states = AutoLevel.entries.map { resolveOn(AppSettings(autoLevelId = it.id)) }
        assertEquals(AutoLevel.entries.map { it.dimPercent }, states.map { it.dimPercent })
        assertEquals(AutoLevel.entries.map { it.warmthPercent }, states.map { it.warmthPercent })
        assertEquals(states.map { it.dimPercent }.sorted().distinct(), states.map { it.dimPercent })
        // The default is gentle and never tints, so black stays black.
        assertTrue(resolveOn(AppSettings()).dimPercent <= 15)
        assertTrue(states.all { it.warmthPercent == 0 })
    }

    @Test
    fun autoLevel_decidesTheNight_whateverWasSetByHandBefore() {
        for (level in AutoLevel.entries) {
            val settings = AppSettings(
                scheduleEnabled = true, autoLevelId = level.id, dimPercent = 77, warmthPercent = 99,
            )
            val night = resolveAt(settings, 23, 30)
            assertEquals(level.dimPercent, night.dimPercent)
            assertEquals(level.warmthPercent, night.warmthPercent)
        }
    }

    @Test
    fun choosingAutoDuringTheDay_leavesThePictureAlone() {
        val noon = resolveAt(AppSettings(scheduleEnabled = true, autoLevelId = AutoLevel.STRONG.id), 12, 0)
        assertFalse(noon.isFilterActive)
        assertEquals(SleepNoiseMode.OFF, noon.noiseBedMode)
        assertEquals(null, noon.targetVolumeCapPercent)
    }

    @Test
    fun softEvening_isLighterAndLeavesTheSoundAlone() {
        val settings = AppSettings(
            scheduleEnabled = true, autoLevelId = AutoLevel.STRONG.id,
            autoAmbientBedEnabled = true, sleepNoiseModeId = SleepNoiseMode.STREAM.id,
        )
        val evening = resolveAt(settings, 21, 30)
        assertEquals(AutoLevel.STRONG.dimPercent / 2, evening.dimPercent)
        assertEquals(SleepNoiseMode.OFF, evening.noiseBedMode)
        assertEquals(null, evening.targetVolumeCapPercent)
        val night = resolveAt(settings, 23, 30)
        assertEquals(SleepNoiseMode.STREAM, night.noiseBedMode)
        assertEquals(settings.nightVolumePercent, night.targetVolumeCapPercent)
    }

    @Test
    fun timer_getsDarkerAndQuieterAndPausesAtTheEnd() {
        val start = 10_000_000L
        val settings = AppSettings(
            driftDurationMinutes = 60, driftStartEpochMillis = start, nightVolumePercent = 24,
            sleepWhisperVolumePercent = 8, driftEndActionId = DriftEndAction.PAUSE_MEDIA.id,
        )
        val early = resolveOn(settings, now = start + 15 * 60_000L)
        assertEquals(20, early.targetVolumeCapPercent)
        assertFalse(early.shouldTriggerMediaPause)
        val done = resolveOn(settings, now = start + 60 * 60_000L)
        assertEquals(AutoLevel.GENTLE.dimPercent + AppSettings.TIMER_EXTRA_DIM_PERCENT, done.dimPercent)
        assertEquals(8, done.targetVolumeCapPercent)
        assertTrue(done.shouldTriggerMediaPause)
        assertEquals(null, resolveOn(settings.copy(autoVolumeDriftEnabled = false), now = start + 15 * 60_000L).targetVolumeCapPercent)
    }

    @Test
    fun sleepSound_playsOnlyWhenOneWasChosen() {
        assertEquals(SleepNoiseMode.OFF, resolveOn(AppSettings()).noiseBedMode)
        assertEquals(SleepNoiseMode.OFF, resolveOn(AppSettings(autoAmbientBedEnabled = true)).noiseBedMode)
        val chosen = AppSettings(autoAmbientBedEnabled = true, sleepNoiseModeId = SleepNoiseMode.OCEAN.id)
        assertEquals(SleepNoiseMode.OCEAN, resolveOn(chosen).noiseBedMode)
    }

    @Test
    fun turnOffAtTheEnd_pausesOnceAndNeverEarly() {
        val start = 10_000_000L
        val settings = AppSettings(
            driftDurationMinutes = 30, driftStartEpochMillis = start, driftEndActionId = DriftEndAction.TURN_OFF_TV.id,
        )
        assertFalse(resolveOn(settings, now = start + 29 * 60_000L).shouldTurnOff)
        val done = resolveOn(settings, now = start + 30 * 60_000L)
        assertTrue(done.shouldTurnOff)
        assertTrue(done.shouldTriggerMediaPause)
        assertFalse(done.shouldEngageSleepCurtain)
        assertFalse(resolveOn(settings.copy(driftCompletedHandled = true), now = start + 31 * 60_000L).shouldTurnOff)
        val other = settings.copy(driftEndActionId = DriftEndAction.CURTAIN_AND_PAUSE.id)
        assertFalse(resolveOn(other, now = start + 30 * 60_000L).shouldTurnOff)
    }

    @Test
    fun driftEndAction_sleepCurtainAndPause_triggersBothWhenComplete() {
        val startMillis = 20_000_000L
        val settings = AppSettings(
            filterEnabled = true,
            driftDurationMinutes = 30,
            driftStartEpochMillis = startMillis,
            autoModeEnabled = false,
            driftEndActionId = DriftEndAction.CURTAIN_AND_PAUSE.id,
            driftCompletedHandled = false,
        )

        val completed = AutoSleepResolver.resolveEffectiveState(
            settings = settings,
            scheduleEvaluation = lateNightScheduleEval(active = false),
            nowEpochMillis = startMillis + (30 * 60_000L),
        )

        assertTrue(completed.shouldEngageSleepCurtain)
        assertTrue(completed.shouldTriggerMediaPause)
    }

    @Test
    fun finishedTimer_clearsTheNextMorning() {
        val zone = ZoneId.of("America/New_York")
        fun morningAfter(day: Int, hour: Int, minutes: Int) = ScheduleCalculator.morningAfterTimer(
            AppSettings(
                driftDurationMinutes = minutes,
                driftStartEpochMillis = ZonedDateTime.of(2026, 12, day, hour, 0, 0, 0, zone).toInstant().toEpochMilli(),
            ),
            zone,
        )
        val next = ZonedDateTime.of(2026, 12, 22, 7, 0, 0, 0, zone)
        assertEquals(next, morningAfter(21, 22, 60))
        assertEquals(next, morningAfter(22, 1, 90))
        // A nap that ends after 7 AM keeps its dimming until the next day.
        assertEquals(next, morningAfter(21, 7, 30))
    }

    @Test
    fun ownLevel_isUsedOnlyWithoutAnAutoLevel() {
        assertEquals(40 to 60, AppSettings(autoModeEnabled = false, dimPercent = 40, warmthPercent = 60).levels)
        assertEquals(AutoLevel.GENTLE.dimPercent to 0, AppSettings(dimPercent = 40, warmthPercent = 60).levels)
        val phone = AppSettings.handheldDefaults()
        assertEquals(AutoLevel.GENTLE, phone.chosenLevel)
        assertEquals(null, phone.copy(dimPercent = 11).chosenLevel)
    }

    @Test
    fun extraDim_isMuchDarkerButStillEndsWithTheWakeUp() {
        val plain = resolveOn(AppSettings())
        val extra = resolveOn(AppSettings(extraDimEnabled = true))
        assertEquals(plain.dimPercent + AppSettings.EXTRA_DIM_PERCENT, extra.dimPercent)
        assertEquals(plain.warmthPercent, extra.warmthPercent)
        val darkest = AppSettings(autoModeEnabled = false, dimPercent = 100)
        assertEquals(resolveOn(darkest).dimPercent, resolveOn(darkest.copy(extraDimEnabled = true)).dimPercent)
        val night = AppSettings(scheduleEnabled = true, wakeFadeMinutes = 30, extraDimEnabled = true)
        assertTrue(resolveAt(night, 6, 59).dimPercent <= 3)
        assertFalse(resolveAt(night, 13, 0).isFilterActive)
    }
}

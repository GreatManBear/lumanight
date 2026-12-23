package com.lumanight.tv.engine

import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.SleepNoiseMode
import com.lumanight.tv.scheduler.ScheduleCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class HandheldDefaultsTest {

    private val now = 10_000_000L

    private fun resolve(settings: AppSettings) = AutoSleepResolver.resolveEffectiveState(
        settings = settings,
        scheduleEvaluation = ScheduleCalculator.evaluateSchedule(
            ZonedDateTime.of(2026, 12, 21, 23, 0, 0, 0, ZoneId.of("America/New_York")), settings,
        ),
        capabilities = CapabilityFlags(),
        nowEpochMillis = now,
    )

    @Test
    fun phoneDefaults_everythingStartsOff() {
        val phone = AppSettings.handheldDefaults()
        assertFalse(resolve(phone).isFilterActive)
        assertFalse(phone.scheduleEnabled)
        assertFalse(phone.autoVolumeDriftEnabled)
        assertFalse(phone.systemBrightnessSyncEnabled)
        assertFalse(phone.autoAmbientBedEnabled)
        assertFalse(phone.darkClockOnCurtain)
        assertEquals(0L, phone.driftStartEpochMillis)
    }

    @Test
    fun tvEasyButton_turnsOnTheFullNightSetup() {
        val state = resolve(AppSettings(filterEnabled = true))
        assertTrue(state.isFilterActive)
        assertTrue(state.dimPercent > 0)
        assertTrue(state.audioConfig.dspEnabled)
    }

    @Test
    fun phoneDefaults_onlyDimAndTint() {
        val state = resolve(AppSettings.handheldDefaults().copy(filterEnabled = true))
        assertTrue(state.isFilterActive)
        assertEquals(30, state.dimPercent)
        assertEquals(40, state.warmthPercent)
        assertEquals(0, state.antiFlashPercent)
        assertEquals(0, state.edgeVignettePercent)
        assertFalse(state.audioConfig.dspEnabled)
        assertNull(state.targetVolumeCapPercent)
        assertEquals(SleepNoiseMode.OFF, state.noiseBedMode)
    }

    @Test
    fun phoneTimer_changesVolumeOnlyWhenOptedIn() {
        val running = AppSettings.handheldDefaults().copy(
            filterEnabled = true,
            driftDurationMinutes = 60,
            driftStartEpochMillis = now - 30 * 60_000L,
        )
        assertNull(resolve(running).targetVolumeCapPercent)
        assertNotNull(resolve(running.copy(autoVolumeDriftEnabled = true)).targetVolumeCapPercent)
    }

    @Test
    fun timer_neverBrightensAndEndsDarker() {
        fun dimAt(minutes: Int, base: AppSettings) = resolve(
            base.copy(filterEnabled = true, driftDurationMinutes = 60, driftStartEpochMillis = now - minutes * 60_000L),
        ).dimPercent
        val phone = AppSettings.handheldDefaults()
        assertEquals(phone.dimPercent, dimAt(0, phone))
        assertEquals(phone.dimPercent + AppSettings.TIMER_EXTRA_DIM_PERCENT, dimAt(60, phone))
        val dark = phone.copy(dimPercent = AppSettings.MAX_DIM_PERCENT)
        assertEquals(AppSettings.MAX_DIM_PERCENT, dimAt(30, dark))
        // TV easy mode
        val tv = AppSettings()
        assertTrue(dimAt(60, tv) >= dimAt(0, tv))
        assertEquals(resolve(tv.copy(filterEnabled = true)).dimPercent, dimAt(0, tv))
    }

    @Test
    fun phoneSunsetSchedule_startsAtSunset() {
        val phone = AppSettings.handheldDefaults().copy(scheduleEnabled = true, useSolarSchedule = true)
        val times = ScheduleCalculator.resolveBoundaries(phone, 355, "America/New_York")
        assertEquals(times.eveningStartMinutes, times.nightStartMinutes)
        assertEquals(30, resolve(phone).dimPercent)
    }

    @Test
    fun sleepSound_isPartOfTheTvNightButNeverOfAPhoneByDefault() {
        assertEquals(SleepNoiseMode.SOFT_RAIN, resolve(AppSettings(scheduleEnabled = true)).noiseBedMode)
        val phone = AppSettings.handheldDefaults().copy(scheduleEnabled = true)
        assertEquals(SleepNoiseMode.OFF, resolve(phone).noiseBedMode)
    }
}

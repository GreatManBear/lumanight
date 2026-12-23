package com.lumanight.tv.engine

import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.AutoLevel
import com.lumanight.tv.model.ColorSpectrumMode
import com.lumanight.tv.model.DisplayPanelProfile
import com.lumanight.tv.model.DisplayPanelSelection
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
            settings, ScheduleCalculator.evaluateSchedule(now, settings), CapabilityFlags(), now.toInstant().toEpochMilli(),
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
            assertTrue(lastMinute.dimPercent <= 3 && lastMinute.edgeVignettePercent <= 2)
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
        capabilities: CapabilityFlags = CapabilityFlags(),
        now: Long = 1_000_000L,
    ) = AutoSleepResolver.resolveEffectiveState(settings.copy(filterEnabled = true), lateNightScheduleEval(false), capabilities, now)

    @Test
    fun autoLevels_areAmberAndGetStrongerInOrder() {
        val states = AutoLevel.entries.map { resolveOn(AppSettings(autoLevelId = it.id)) }
        states.forEach { assertEquals(ColorSpectrumMode.WARM_AMBER, it.spectrumMode) }
        assertEquals(AutoLevel.entries.map { it.dimPercent }, states.map { it.dimPercent })
        assertEquals(AutoLevel.entries.map { it.warmthPercent }, states.map { it.warmthPercent })
        assertEquals(states.map { it.dimPercent }.sorted().distinct(), states.map { it.dimPercent })
        // The default stays close to a phone's night light: mostly warmth, hardly any dimming, no haze.
        val gentle = resolveOn(AppSettings())
        assertTrue(gentle.dimPercent <= 15)
        states.forEach { assertEquals(0, it.antiFlashPercent + it.edgeVignettePercent) }
    }

    @Test
    fun autoLevel_decidesTheNight_whateverWasSetByHandBefore() {
        for (level in AutoLevel.entries) {
            val settings = AppSettings(
                scheduleEnabled = true, autoLevelId = level.id, selectedNightPresetId = "deep_sleep",
                colorSpectrumModeId = ColorSpectrumMode.DEEP_SLEEP_RED.id, dimPercent = 77, warmthPercent = 99,
            )
            val night = resolveAt(settings, 23, 30)
            assertEquals(level.dimPercent, night.dimPercent)
            assertEquals(level.warmthPercent, night.warmthPercent)
            assertEquals(ColorSpectrumMode.WARM_AMBER, night.spectrumMode)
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
        val settings = AppSettings(scheduleEnabled = true, autoLevelId = AutoLevel.STRONG.id)
        val evening = resolveAt(settings, 21, 30)
        assertEquals(AutoLevel.STRONG.dimPercent / 2, evening.dimPercent)
        assertEquals(SleepNoiseMode.OFF, evening.noiseBedMode)
        assertEquals(null, evening.targetVolumeCapPercent)
        val night = resolveAt(settings, 23, 30)
        assertEquals(SleepNoiseMode.SOFT_RAIN, night.noiseBedMode)
        assertEquals(settings.nightVolumePercent, night.targetVolumeCapPercent)
    }

    @Test
    fun steadyLevels_matchWhatTheLevelShows() {
        val levels = AutoSleepResolver.steadyLevels(AppSettings(autoLevelId = AutoLevel.MEDIUM.id))
        assertEquals(AutoLevel.MEDIUM.dimPercent, levels.dimPercent)
        assertEquals(AutoLevel.MEDIUM.warmthPercent, levels.warmthPercent)
        assertEquals(ColorSpectrumMode.WARM_AMBER, levels.spectrum)
        val byHand = AutoSleepResolver.steadyLevels(AppSettings(autoModeEnabled = false, dimPercent = 20, warmthPercent = 10))
        assertEquals(20, byHand.dimPercent)
        assertEquals(10, byHand.warmthPercent)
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
        assertEquals(ColorSpectrumMode.WARM_AMBER, done.spectrumMode)
        assertEquals(AutoLevel.GENTLE.dimPercent + AppSettings.TIMER_EXTRA_DIM_PERCENT, done.dimPercent)
        assertEquals(8, done.targetVolumeCapPercent)
        assertTrue(done.shouldTriggerMediaPause)
        assertEquals(null, resolveOn(settings.copy(autoVolumeDriftEnabled = false), now = start + 15 * 60_000L).targetVolumeCapPercent)
    }

    @Test
    fun hdrAndDarkRoom_dimALittleMoreButStayInProportion() {
        val bright = CapabilityFlags(isHdrCurrentlyActive = true, ambientLux = 1.2f)
        assertEquals(2 * (AutoLevel.GENTLE.dimPercent / 3), resolveOn(AppSettings(), bright).extraDimBoostPercent)
        assertEquals(22, resolveOn(AppSettings(autoLevelId = AutoLevel.STRONG.id), bright).extraDimBoostPercent)
    }

    @Test
    fun sleepSoundSwitchedOnWithoutAChoice_playsRain() {
        assertEquals(SleepNoiseMode.SOFT_RAIN, resolveOn(AppSettings(sleepNoiseModeId = SleepNoiseMode.OFF.id)).noiseBedMode)
        assertEquals(SleepNoiseMode.OFF, resolveOn(AppSettings(autoAmbientBedEnabled = false)).noiseBedMode)
    }

    @Test
    fun disablingAutoBlueLight_forcesNeutralDimAndZeroWarmth() {
        val settings = AppSettings(
            filterEnabled = true,
            autoModeEnabled = true,
            autoBlueLightEnabled = false,
        )

        val resolved = AutoSleepResolver.resolveEffectiveState(
            settings = settings,
            scheduleEvaluation = lateNightScheduleEval(active = false),
            capabilities = CapabilityFlags(),
            nowEpochMillis = 1_000_000L,
        )

        assertEquals(ColorSpectrumMode.NEUTRAL_DIM, resolved.spectrumMode)
        assertEquals(0, resolved.warmthPercent)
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
            edgeVignettePercent = 25,
            driftCompletedHandled = false,
        )

        val completed = AutoSleepResolver.resolveEffectiveState(
            settings = settings,
            scheduleEvaluation = lateNightScheduleEval(active = false),
            capabilities = CapabilityFlags(),
            nowEpochMillis = startMillis + (30 * 60_000L),
        )

        assertTrue(completed.shouldEngageSleepCurtain)
        assertTrue(completed.shouldTriggerMediaPause)
        assertEquals(25, completed.edgeVignettePercent)
    }

    @Test
    fun panelOptimization_appliesOledVaIpsTnAndProjectorTuningCorrectly() {
        val oledSettings = AppSettings(
            filterEnabled = true,
            autoModeEnabled = false,
            displayPanelSelectionId = DisplayPanelSelection.OLED.id,
            edgeVignettePercent = 15,
        )
        val oledResolved = AutoSleepResolver.resolveEffectiveState(
            settings = oledSettings,
            scheduleEvaluation = lateNightScheduleEval(active = false),
            capabilities = CapabilityFlags(),
            nowEpochMillis = 1_000_000L,
        )
        assertEquals(DisplayPanelProfile.OLED, oledResolved.effectivePanelProfile)
        assertEquals(0f, oledResolved.blackFloorLiftScale, 0.001f)
        assertTrue(oledResolved.fastOledBurnInOrbit)
        assertEquals(25, oledResolved.edgeVignettePercent)

        val vaSettings = AppSettings(
            filterEnabled = true,
            autoModeEnabled = false,
            displayPanelSelectionId = DisplayPanelSelection.VA_MINI_LED.id,
            systemBrightnessSyncEnabled = true,
            systemBrightnessPercent = 15,
            hdrExtraDimPercent = 12,
            antiFlashSoftenerPercent = 12,
        )
        val vaResolved = AutoSleepResolver.resolveEffectiveState(
            settings = vaSettings,
            scheduleEvaluation = lateNightScheduleEval(active = false),
            capabilities = CapabilityFlags(isHdrCurrentlyActive = true),
            nowEpochMillis = 1_000_000L,
        )
        assertEquals(DisplayPanelProfile.VA_MINI_LED, vaResolved.effectivePanelProfile)
        assertEquals(15, vaResolved.systemBrightnessPercent)
        assertEquals(17, vaResolved.extraDimBoostPercent)
        assertEquals(20, vaResolved.antiFlashPercent)

        val ipsResolved = AutoSleepResolver.resolveEffectiveState(
            settings = AppSettings(
                filterEnabled = true,
                autoModeEnabled = false,
                displayPanelSelectionId = DisplayPanelSelection.IPS_ADS.id,
                edgeVignettePercent = 15,
                systemBrightnessSyncEnabled = true,
                systemBrightnessPercent = 20,
            ),
            scheduleEvaluation = lateNightScheduleEval(active = false),
            capabilities = CapabilityFlags(),
            nowEpochMillis = 1_000_000L,
        )
        assertTrue(ipsResolved.cornerGlowMaskActive)
        assertEquals(0f, ipsResolved.blackFloorLiftScale, 0.001f)
        assertEquals(23, ipsResolved.edgeVignettePercent)
        assertEquals(15, ipsResolved.systemBrightnessPercent)

        val tnResolved = AutoSleepResolver.resolveEffectiveState(
            settings = AppSettings(
                filterEnabled = true,
                autoModeEnabled = false,
                warmthPercent = 50,
                displayPanelSelectionId = DisplayPanelSelection.TN_LCD.id,
                tnBedVerticalCompPercent = 18,
            ),
            scheduleEvaluation = lateNightScheduleEval(active = false),
            capabilities = CapabilityFlags(),
            nowEpochMillis = 1_000_000L,
        )
        assertEquals(18, tnResolved.verticalViewingCompPercent)
        assertEquals(60, tnResolved.warmthPercent)

        val projectorResolved = AutoSleepResolver.resolveEffectiveState(
            settings = AppSettings(
                filterEnabled = true,
                autoModeEnabled = false,
                antiFlashSoftenerPercent = 15,
                edgeVignettePercent = 10,
                displayPanelSelectionId = DisplayPanelSelection.PROJECTOR.id,
            ),
            scheduleEvaluation = lateNightScheduleEval(active = false),
            capabilities = CapabilityFlags(),
            nowEpochMillis = 1_000_000L,
        )
        assertEquals(DisplayPanelProfile.PROJECTOR, projectorResolved.effectivePanelProfile)
        assertEquals(0f, projectorResolved.blackFloorLiftScale, 0.001f)
        assertEquals(25, projectorResolved.antiFlashPercent)
        assertEquals(16, projectorResolved.edgeVignettePercent)
    }
}

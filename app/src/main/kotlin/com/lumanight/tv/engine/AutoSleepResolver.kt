package com.lumanight.tv.engine

import com.lumanight.tv.audio.VolumeTargetCalculator
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.ColorSpectrumMode
import com.lumanight.tv.model.CompressionStrength
import com.lumanight.tv.model.DisplayPanelProfile
import com.lumanight.tv.model.DisplayPanelSelection
import com.lumanight.tv.model.DriftEndAction
import com.lumanight.tv.model.DspAttachMode
import com.lumanight.tv.model.ManualLevels
import com.lumanight.tv.model.SleepNoiseMode
import com.lumanight.tv.scheduler.ScheduleCalculator
import com.lumanight.tv.scheduler.ScheduleEvaluation
import com.lumanight.tv.scheduler.SchedulePhase
import kotlin.math.roundToInt

/**
 * Pure hardware-independent subset of detected capabilities used by [AutoSleepResolver].
 */
data class CapabilityFlags(
    val isHdrCurrentlyActive: Boolean = false,
    val ambientLux: Float? = null,
    val isVolumeFixed: Boolean = false,
    val supportsGlobalSession0Dsp: Boolean = false,
    val detectedPanelProfile: DisplayPanelProfile = DisplayPanelProfile.BALANCED_LCD,
)

data class ResolvedAudioConfig(
    val dspEnabled: Boolean,
    val attachMode: DspAttachMode,
    val subBassCutDb: Int,
    val lowMidDb: Int,
    val dialogueClarityDb: Int,
    val trebleSoftenDb: Int,
    val compression: CompressionStrength,
    val limiterCeilingDb: Int,
    val makeupGainDb: Int,
    val narrowSoundstage: Boolean,
)

data class ResolvedNightState(
    val isFilterActive: Boolean,
    val dimPercent: Int,
    val warmthPercent: Int,
    val spectrumMode: ColorSpectrumMode,
    val antiFlashPercent: Int,
    val edgeVignettePercent: Int,
    val extraDimBoostPercent: Int,
    val systemBrightnessSyncEnabled: Boolean,
    val systemBrightnessPercent: Int,
    /** 0 = the person's own brightness, 1 = fully at [systemBrightnessPercent]. Follows the schedule's fades. */
    val systemBrightnessStrength: Float = 1f,
    val driftProgress: Float?,
    val driftRemainingMinutes: Int?,
    val targetVolumeCapPercent: Int?,
    val shouldTriggerMediaPause: Boolean,
    val shouldEngageSleepCurtain: Boolean,
    val noiseBedMode: SleepNoiseMode,
    val noiseBedLevelPercent: Int,
    val audioConfig: ResolvedAudioConfig,
    val effectivePanelProfile: DisplayPanelProfile,
    val panelOptimizationActive: Boolean,
    val blackFloorLiftScale: Float,
    val warmthTintFloorScale: Float,
    val cornerGlowMaskActive: Boolean,
    val verticalViewingCompPercent: Int,
    val fastOledBurnInOrbit: Boolean,
)

/**
 * Pure resolution engine combining user preferences, schedule phase, sleep drift timer,
 * and live TV capability telemetry (HDR spikes, ambient light) into exact runtime parameters.
 */
object AutoSleepResolver {

    fun computeDriftProgress(
        nowEpochMillis: Long,
        driftStartEpochMillis: Long,
        driftDurationMinutes: Int,
    ): Float? {
        if (driftStartEpochMillis <= 0L || driftDurationMinutes <= 0) {
            return null
        }
        val elapsedMillis = (nowEpochMillis - driftStartEpochMillis).coerceAtLeast(0L)
        val totalMillis = driftDurationMinutes * 60_000f
        return (elapsedMillis / totalMillis).coerceIn(0f, 1f)
    }

    fun computeDriftRemainingMinutes(
        nowEpochMillis: Long,
        driftStartEpochMillis: Long,
        driftDurationMinutes: Int,
    ): Int? {
        if (driftStartEpochMillis <= 0L || driftDurationMinutes <= 0) return null
        val totalMillis = driftDurationMinutes * 60_000L
        val remainingMillis = (driftStartEpochMillis + totalMillis - nowEpochMillis).coerceAtLeast(0L)
        // The UI clock can lag the start time by a few seconds; never show more than was asked for.
        return ((remainingMillis + 59_999L) / 60_000L).toInt().coerceAtMost(driftDurationMinutes)
    }

    fun resolveEffectiveState(
        settings: AppSettings,
        scheduleEvaluation: ScheduleEvaluation,
        capabilities: CapabilityFlags,
        nowEpochMillis: Long,
    ): ResolvedNightState {
        val isFilterActive = if (settings.isAutomatic) {
            scheduleEvaluation.effectiveEnabled
        } else {
            settings.filterEnabled
        }

        val driftProgress = computeDriftProgress(
            nowEpochMillis = nowEpochMillis,
            driftStartEpochMillis = settings.driftStartEpochMillis,
            driftDurationMinutes = settings.driftDurationMinutes,
        )
        val driftRemaining = computeDriftRemainingMinutes(
            nowEpochMillis = nowEpochMillis,
            driftStartEpochMillis = settings.driftStartEpochMillis,
            driftDurationMinutes = settings.driftDurationMinutes,
        )

        val (targetDim, targetWarmth) = if (settings.isAutomatic) {
            scheduleEvaluation.fullDimPercent to scheduleEvaluation.fullWarmthPercent
        } else {
            settings.manualLevels
        }
        val fade = scheduleEvaluation.takeIf { settings.isAutomatic && isFilterActive }
        val strength = fade?.strength ?: 1f

        val auto = settings.autoLevel.takeIf { settings.autoModeEnabled }
        val resolvedDim = timerDim(fade?.fadedIn(fade.fadeFromDimPercent, targetDim) ?: targetDim, driftProgress)
        val fadedWarmth = fade?.fadedIn(fade.fadeFromWarmthPercent, targetWarmth) ?: targetWarmth
        val resolvedSpectrum = when {
            auto == null -> ColorSpectrumMode.fromId(settings.colorSpectrumModeId)
            settings.autoBlueLightEnabled -> ColorSpectrumMode.WARM_AMBER
            else -> ColorSpectrumMode.NEUTRAL_DIM
        }
        val resolvedWarmth = if (auto != null && !settings.autoBlueLightEnabled) 0 else fadedWarmth
        val resolvedAntiFlash = if (auto == null) settings.antiFlashSoftenerPercent else 0
        val resolvedVignette = if (auto == null) settings.edgeVignettePercent else 0

        val smartSensorsActive = !settings.autoModeEnabled || settings.autoSmartSensorsAndHdrEnabled
        // In Auto the extras stay in proportion, so a gentle night never turns dark by itself.
        val mostExtraDim = if (auto != null) resolvedDim / 3 else AppSettings.MAX_HDR_EXTRA_DIM_PERCENT
        val hdrBoost = if (smartSensorsActive && capabilities.isHdrCurrentlyActive) {
            settings.hdrExtraDimPercent.coerceIn(0, mostExtraDim)
        } else {
            0
        }
        val luxBoost = if (
            smartSensorsActive &&
            settings.ambientLightAutoBoostEnabled &&
            capabilities.ambientLux != null &&
            capabilities.ambientLux < 5f
        ) {
            minOf(10, mostExtraDim)
        } else {
            0
        }
        val effectivePanelProfile = DisplayPanelSelection.fromId(settings.displayPanelSelectionId).forcedProfile
            ?: capabilities.detectedPanelProfile
        val panelTuningOn = settings.panelNightOptimizationEnabled
        // Panel tuning refines these two effects but never switches them on.
        val antiFlashWanted = resolvedAntiFlash > 0
        val vignetteWanted = resolvedVignette > 0

        var finalWarmth = resolvedWarmth
        var finalAntiFlash = resolvedAntiFlash
        var finalVignette = resolvedVignette
        var finalHdrBoost = hdrBoost
        var finalSystemBrightnessPercent = settings.systemBrightnessPercent
        var blackFloorLiftScale = 1f
        var warmthTintFloorScale = 1f
        var cornerGlowMaskActive = false
        var verticalViewingCompPercent = 0
        var fastOledBurnInOrbit = false

        if (panelTuningOn) {
            when (effectivePanelProfile) {
                DisplayPanelProfile.OLED -> {
                    blackFloorLiftScale = 0f
                    warmthTintFloorScale = 0.62f
                    if (vignetteWanted) {
                        finalVignette += 10
                    }
                    fastOledBurnInOrbit = true
                }

                DisplayPanelProfile.VA_MINI_LED -> {
                    blackFloorLiftScale = 0.65f
                    warmthTintFloorScale = 0.95f
                    if (antiFlashWanted) {
                        finalAntiFlash += 8
                    }
                    if (smartSensorsActive && capabilities.isHdrCurrentlyActive) {
                        finalHdrBoost = (finalHdrBoost + 5).coerceIn(0, minOf(30, mostExtraDim))
                    }
                    if (settings.autoModeEnabled && settings.systemBrightnessSyncEnabled) {
                        finalSystemBrightnessPercent = maxOf(finalSystemBrightnessPercent, 45)
                    }
                }

                DisplayPanelProfile.IPS_ADS -> {
                    blackFloorLiftScale = 0f
                    warmthTintFloorScale = 0.85f
                    cornerGlowMaskActive = vignetteWanted
                    if (vignetteWanted) finalVignette += 8
                    if (settings.systemBrightnessSyncEnabled) {
                        finalSystemBrightnessPercent = (finalSystemBrightnessPercent - 5)
                            .coerceAtLeast(AppSettings.MIN_SYSTEM_BRIGHTNESS_PERCENT)
                    }
                }

                DisplayPanelProfile.TN_LCD -> {
                    blackFloorLiftScale = 0.85f
                    warmthTintFloorScale = 1.0f
                    if (resolvedWarmth > 0 && auto == null) {
                        finalWarmth += 10
                    }
                    verticalViewingCompPercent = settings.tnBedVerticalCompPercent
                        .coerceIn(0, AppSettings.MAX_TN_VERTICAL_COMP_PERCENT)
                }

                DisplayPanelProfile.PROJECTOR -> {
                    blackFloorLiftScale = 0f
                    warmthTintFloorScale = 0.58f
                    if (antiFlashWanted) finalAntiFlash += 10
                    if (vignetteWanted) finalVignette += 6
                }

                DisplayPanelProfile.BALANCED_LCD -> Unit
            }
        }

        val extraDimBoost = ((finalHdrBoost + luxBoost).coerceIn(0, 35) * strength).roundToInt()
        // The timer's extra dimming is included here, so the wake-up really ends at nothing.
        val wakingDim = fade?.waking(resolvedDim) ?: resolvedDim
        val wakingWarmth = fade?.waking(finalWarmth) ?: finalWarmth

        val dspEnabled = isFilterActive && settings.nightSoundEnabled

        val audioConfig = ResolvedAudioConfig(
            dspEnabled = dspEnabled,
            attachMode = DspAttachMode.fromId(settings.dspAttachModeId),
            subBassCutDb = settings.subBassCutDb.coerceIn(AppSettings.MIN_SUB_BASS_DB, AppSettings.MAX_SUB_BASS_DB),
            lowMidDb = settings.lowMidDb.coerceIn(AppSettings.MIN_LOW_MID_DB, AppSettings.MAX_LOW_MID_DB),
            dialogueClarityDb = settings.dialogueClarityDb.coerceIn(AppSettings.MIN_DIALOGUE_DB, AppSettings.MAX_DIALOGUE_DB),
            trebleSoftenDb = settings.trebleSoftenDb.coerceIn(AppSettings.MIN_TREBLE_DB, AppSettings.MAX_TREBLE_DB),
            compression = CompressionStrength.fromId(settings.compressionStrengthId),
            limiterCeilingDb = settings.limiterCeilingDb.coerceIn(AppSettings.MIN_LIMITER_DB, AppSettings.MAX_LIMITER_DB),
            makeupGainDb = settings.makeupGainDb.coerceIn(AppSettings.MIN_MAKEUP_DB, AppSettings.MAX_MAKEUP_DB),
            narrowSoundstage = settings.calmNarrowSoundstage,
        )

        val targetVolumeCapPercent: Int? = when {
            !isFilterActive || !settings.lowerVolumeEnabled -> null
            driftProgress != null -> VolumeTargetCalculator.computeDriftVolumePercent(
                startCapPercent = settings.nightVolumePercent,
                whisperFloorPercent = settings.sleepWhisperVolumePercent,
                driftProgress = driftProgress,
            )
            // Phones only follow the timer. On TVs the soft evening leaves the volume alone; the night turns it down.
            settings.isHandheld || scheduleEvaluation.phase == SchedulePhase.EVENING -> null
            else -> settings.nightVolumePercent
        }

        val configuredEndAction = DriftEndAction.fromId(settings.driftEndActionId)
        val effectiveEndAction = if (
            configuredEndAction == DriftEndAction.KEEP_PLAYING_WHISPER &&
            settings.pauseMediaOnDriftEnd
        ) {
            DriftEndAction.PAUSE_MEDIA
        } else {
            configuredEndAction
        }

        val driftFinishedNow = isFilterActive &&
            driftProgress != null &&
            driftProgress >= 1.0f &&
            !settings.driftCompletedHandled

        val shouldPause = driftFinishedNow && (
            effectiveEndAction == DriftEndAction.PAUSE_MEDIA ||
                effectiveEndAction == DriftEndAction.CURTAIN_AND_PAUSE
            )

        val shouldCurtain = driftFinishedNow && (
            effectiveEndAction == DriftEndAction.ENGAGE_SLEEP_CURTAIN ||
                effectiveEndAction == DriftEndAction.CURTAIN_AND_PAUSE
            )

        val configuredNoiseMode = SleepNoiseMode.fromId(settings.sleepNoiseModeId)
        val noiseBedMode = when {
            !isFilterActive -> SleepNoiseMode.OFF
            !settings.autoAmbientBedEnabled -> SleepNoiseMode.OFF
            // For falling asleep, not for the soft evening before it. It fades away with the gentle wake-up.
            settings.isAutomatic && scheduleEvaluation.phase == SchedulePhase.EVENING -> SleepNoiseMode.OFF
            configuredNoiseMode == SleepNoiseMode.OFF -> SleepNoiseMode.SOFT_RAIN
            else -> configuredNoiseMode
        }

        return ResolvedNightState(
            isFilterActive = isFilterActive,
            dimPercent = wakingDim.coerceIn(0, AppSettings.MAX_DIM_PERCENT),
            warmthPercent = wakingWarmth.coerceIn(0, AppSettings.MAX_WARMTH_PERCENT),
            spectrumMode = resolvedSpectrum,
            antiFlashPercent = (finalAntiFlash.coerceIn(0, AppSettings.MAX_ANTI_FLASH_PERCENT) * strength).roundToInt(),
            edgeVignettePercent = (finalVignette.coerceIn(0, AppSettings.MAX_EDGE_VIGNETTE_PERCENT) * strength).roundToInt(),
            extraDimBoostPercent = extraDimBoost,
            systemBrightnessSyncEnabled = isFilterActive && settings.systemBrightnessSyncEnabled,
            systemBrightnessPercent = finalSystemBrightnessPercent.coerceIn(
                AppSettings.MIN_SYSTEM_BRIGHTNESS_PERCENT,
                AppSettings.MAX_SYSTEM_BRIGHTNESS_PERCENT,
            ),
            systemBrightnessStrength = strength,
            driftProgress = driftProgress,
            driftRemainingMinutes = driftRemaining,
            targetVolumeCapPercent = targetVolumeCapPercent,
            shouldTriggerMediaPause = shouldPause,
            shouldEngageSleepCurtain = shouldCurtain,
            noiseBedMode = noiseBedMode,
            noiseBedLevelPercent = (
                settings.sleepNoiseLevelPercent.coerceIn(
                    AppSettings.MIN_NOISE_LEVEL_PERCENT,
                    AppSettings.MAX_NOISE_LEVEL_PERCENT,
                ) * (fade?.wakeLevel ?: 1f)
                ).roundToInt(),
            audioConfig = audioConfig,
            effectivePanelProfile = effectivePanelProfile,
            panelOptimizationActive = panelTuningOn,
            blackFloorLiftScale = blackFloorLiftScale,
            warmthTintFloorScale = warmthTintFloorScale,
            cornerGlowMaskActive = cornerGlowMaskActive,
            verticalViewingCompPercent = (verticalViewingCompPercent * strength).roundToInt(),
            fastOledBurnInOrbit = fastOledBurnInOrbit,
        )
    }

    /** What is on screen once fades and timers are left out: the levels to start from when fine-tuning by hand. */
    fun steadyLevels(settings: AppSettings): ManualLevels {
        val (dim, warmth) = if (settings.isAutomatic) {
            ScheduleCalculator.nightTargets(settings)
        } else {
            settings.manualLevels
        }
        val state = resolveEffectiveState(
            settings = settings.copy(
                filterEnabled = true,
                scheduleEnabled = false,
                darkRoomEnabled = false,
                driftStartEpochMillis = 0L,
                dimPercent = dim,
                warmthPercent = warmth,
                panelNightOptimizationEnabled = false, // still added on top of manual levels
            ),
            scheduleEvaluation = ScheduleEvaluation(SchedulePhase.LATE_NIGHT, true, dim, warmth),
            capabilities = CapabilityFlags(),
            nowEpochMillis = 0L,
        )
        return ManualLevels(
            dimPercent = state.dimPercent,
            warmthPercent = state.warmthPercent,
            spectrum = state.spectrumMode,
            antiFlashPercent = state.antiFlashPercent,
            edgeVignettePercent = state.edgeVignettePercent,
        )
    }

    /** The timer starts at the chosen level and only gets darker, so starting it never brightens the room. */
    private fun timerDim(base: Int, driftProgress: Float?): Int = if (driftProgress == null) {
        base
    } else {
        lerpInt(base, maxOf(base, (base + AppSettings.TIMER_EXTRA_DIM_PERCENT).coerceAtMost(AppSettings.MAX_DIM_PERCENT)), driftProgress)
    }

    private fun lerpInt(start: Int, end: Int, fraction: Float): Int =
        (start + (end - start) * fraction.coerceIn(0f, 1f)).roundToInt()
}

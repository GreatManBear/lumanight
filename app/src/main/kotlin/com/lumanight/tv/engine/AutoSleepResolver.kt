package com.lumanight.tv.engine

import com.lumanight.tv.audio.VolumeTargetCalculator
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.CompressionStrength
import com.lumanight.tv.model.DriftEndAction
import com.lumanight.tv.model.DspAttachMode
import com.lumanight.tv.model.SleepNoiseMode
import com.lumanight.tv.scheduler.ScheduleEvaluation
import com.lumanight.tv.scheduler.SchedulePhase
import kotlin.math.roundToInt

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
    val systemBrightnessSyncEnabled: Boolean,
    val systemBrightnessPercent: Int,
    /** 0 = the person's own brightness, 1 = fully at [systemBrightnessPercent]. Follows the schedule's fades. */
    val systemBrightnessStrength: Float = 1f,
    val driftProgress: Float?,
    val driftRemainingMinutes: Int?,
    val targetVolumeCapPercent: Int?,
    val shouldTriggerMediaPause: Boolean,
    val shouldEngageSleepCurtain: Boolean,
    val shouldTurnOff: Boolean,
    val noiseBedMode: SleepNoiseMode,
    val noiseBedLevelPercent: Int,
    val audioConfig: ResolvedAudioConfig,
)

/** Works out what the screen and the sound should do right now, from the settings, the schedule and the sleep timer. */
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
        nowEpochMillis: Long,
    ): ResolvedNightState {
        val isFilterActive = if (settings.isAutomatic) {
            scheduleEvaluation.effectiveEnabled
        } else {
            settings.filterEnabled && !scheduleEvaluation.isPausedOutside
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
            settings.levels
        }
        val fade = scheduleEvaluation.takeIf { settings.isAutomatic && isFilterActive }
        // The timer's extra dimming comes before the wake-up, so the wake-up really ends at nothing.
        val extraDim = if (settings.extraDimEnabled) AppSettings.EXTRA_DIM_PERCENT else 0
        val dim = timerDim(fade?.fadedIn(fade.fadeFromDimPercent, targetDim) ?: targetDim, driftProgress) + extraDim
        val warmth = fade?.fadedIn(fade.fadeFromWarmthPercent, targetWarmth) ?: targetWarmth

        val audioConfig = nightSound(settings, enabled = isFilterActive && settings.nightSoundEnabled)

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

        val endAction = DriftEndAction.fromId(settings.driftEndActionId)
        val driftFinishedNow = isFilterActive &&
            driftProgress != null &&
            driftProgress >= 1.0f &&
            !settings.driftCompletedHandled

        val shouldPause = driftFinishedNow && (
            endAction == DriftEndAction.PAUSE_MEDIA ||
                endAction == DriftEndAction.CURTAIN_AND_PAUSE ||
                endAction == DriftEndAction.TURN_OFF_TV
            )

        val shouldCurtain = driftFinishedNow && (
            endAction == DriftEndAction.ENGAGE_SLEEP_CURTAIN ||
                endAction == DriftEndAction.CURTAIN_AND_PAUSE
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
            dimPercent = (fade?.waking(dim) ?: dim).coerceIn(0, AppSettings.MAX_DIM_PERCENT),
            warmthPercent = (fade?.waking(warmth) ?: warmth).coerceIn(0, AppSettings.MAX_WARMTH_PERCENT),
            systemBrightnessSyncEnabled = isFilterActive && settings.systemBrightnessSyncEnabled,
            systemBrightnessPercent = settings.systemBrightnessPercent.coerceIn(
                AppSettings.MIN_SYSTEM_BRIGHTNESS_PERCENT,
                AppSettings.MAX_SYSTEM_BRIGHTNESS_PERCENT,
            ),
            systemBrightnessStrength = fade?.strength ?: 1f,
            driftProgress = driftProgress,
            driftRemainingMinutes = driftRemaining,
            targetVolumeCapPercent = targetVolumeCapPercent,
            shouldTriggerMediaPause = shouldPause,
            shouldEngageSleepCurtain = shouldCurtain,
            shouldTurnOff = driftFinishedNow && endAction == DriftEndAction.TURN_OFF_TV,
            noiseBedMode = noiseBedMode,
            noiseBedLevelPercent = (
                settings.sleepNoiseLevelPercent.coerceIn(
                    AppSettings.MIN_NOISE_LEVEL_PERCENT,
                    AppSettings.MAX_NOISE_LEVEL_PERCENT,
                ) * (fade?.wakeLevel ?: 1f)
                ).roundToInt(),
            audioConfig = audioConfig,
        )
    }

    /** The chosen sound style, whether or not the night has started. */
    fun nightSound(settings: AppSettings, enabled: Boolean) = ResolvedAudioConfig(
        dspEnabled = enabled,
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

    /** The timer starts at the chosen level and only gets darker, so starting it never brightens the room. */
    private fun timerDim(base: Int, driftProgress: Float?): Int = if (driftProgress == null) {
        base
    } else {
        lerpInt(base, maxOf(base, (base + AppSettings.TIMER_EXTRA_DIM_PERCENT).coerceAtMost(AppSettings.MAX_DIM_PERCENT)), driftProgress)
    }

    private fun lerpInt(start: Int, end: Int, fraction: Float): Int =
        (start + (end - start) * fraction.coerceIn(0f, 1f)).roundToInt()
}

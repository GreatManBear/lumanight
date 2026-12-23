package com.lumanight.tv.model

import com.lumanight.tv.scheduler.LatitudeZone
import java.time.DayOfWeek

/**
 * Persistent user settings for LumaNight TV across Auto Sleep, Drift Timer,
 * Solar Schedule, Advanced Display, and Advanced Sound controls.
 */
data class AppSettings(
    val filterEnabled: Boolean = false,
    val selectedPresetId: String = NightPreset.LATE_NIGHT.id,
    val dimPercent: Int = NightPreset.LATE_NIGHT.dimPercent,
    val warmthPercent: Int = NightPreset.LATE_NIGHT.warmthPercent,
    val customDimPercent: Int = 40,
    val customWarmthPercent: Int = 50,
    val scheduleEnabled: Boolean = false,

    // A manual on/off while the schedule is armed. It holds until this time, then the schedule carries on.
    val overrideOn: Boolean = false,
    val overrideUntilEpochMillis: Long = 0L,

    // Turn on whenever the room is dark (needs a light sensor). Used instead of the schedule, never with it.
    val darkRoomEnabled: Boolean = false,

    val eveningStageEnabled: Boolean = true,
    val eveningStartMinutes: Int = DEFAULT_EVENING_START_MINUTES,
    val nightStartMinutes: Int = DEFAULT_NIGHT_START_MINUTES,
    val dayStartMinutes: Int = DEFAULT_DAY_START_MINUTES,

    // Which nights the hours above are for. Null means "same as the hours above" until they are changed.
    val scheduleRepeatId: String = ScheduleRepeat.EVERY_NIGHT.id,
    val weekendStartMinutes: Int? = null,
    val weekendEndMinutes: Int? = null,
    val nightPicks: List<NightPlan>? = null,

    /** Fades the filter out over this long before the end time. 0 = switch off at the end time. */
    val wakeFadeMinutes: Int = 0,

    val selectedNightPresetId: String = NightPreset.LATE_NIGHT.id,
    val fadeDurationMinutes: Int = DEFAULT_FADE_DURATION_MINUTES,
    val autoNightVolumeEnabled: Boolean = false,
    val nightVolumePercent: Int = DEFAULT_NIGHT_VOLUME_PERCENT,
    val dialogueBoostEnabled: Boolean = true,
    val hasAcceptedOverlayDisclosure: Boolean = false,
    val lastAutoPhaseApplied: String = "",

    /** TV: the picture follows [autoLevelId]. False once a person sets their own levels. */
    val autoModeEnabled: Boolean = true,
    val autoLevelId: String = AutoLevel.GENTLE.id,
    val autoBlueLightEnabled: Boolean = true,
    val autoSmartSensorsAndHdrEnabled: Boolean = true,
    val autoNightSoundEnabled: Boolean = true,
    val autoVolumeDriftEnabled: Boolean = true,
    val autoAmbientBedEnabled: Boolean = true,

    // Sleep Drift Timer
    val driftDurationMinutes: Int = DEFAULT_DRIFT_DURATION_MINUTES,
    val driftStartEpochMillis: Long = 0L,
    val pauseMediaOnDriftEnd: Boolean = false,
    val driftEndActionId: String = DriftEndAction.KEEP_PLAYING_WHISPER.id,
    val darkClockOnCurtain: Boolean = true,
    val driftCompletedHandled: Boolean = false,

    // Solar Schedule (offline sunset / sunrise)
    val useSolarSchedule: Boolean = false,
    val latitudeZoneId: String = LatitudeZone.AUTO_TIMEZONE.id,
    val solarSunsetOffsetMinutes: Int = 0,

    // Advanced Display knobs
    val displayPanelSelectionId: String = DisplayPanelSelection.AUTO.id,
    val panelNightOptimizationEnabled: Boolean = true,
    val tnBedVerticalCompPercent: Int = DEFAULT_TN_VERTICAL_COMP_PERCENT,
    val colorSpectrumModeId: String = ColorSpectrumMode.WARM_AMBER.id,
    val antiFlashSoftenerPercent: Int = DEFAULT_ANTI_FLASH_PERCENT,
    val edgeVignettePercent: Int = DEFAULT_EDGE_VIGNETTE_PERCENT,
    val hdrExtraDimPercent: Int = DEFAULT_HDR_EXTRA_DIM_PERCENT,
    val ambientLightAutoBoostEnabled: Boolean = true,
    val systemBrightnessSyncEnabled: Boolean = false,
    val systemBrightnessPercent: Int = DEFAULT_SYSTEM_BRIGHTNESS_PERCENT,

    // Advanced Sound knobs
    val soundProfilePresetId: String = SoundProfilePreset.BALANCED_NIGHT.id,
    val dspAttachModeId: String = DspAttachMode.AUTO.id,
    val subBassCutDb: Int = SoundProfilePreset.BALANCED_NIGHT.subBassCutDb,
    val lowMidDb: Int = SoundProfilePreset.BALANCED_NIGHT.lowMidDb,
    val dialogueClarityDb: Int = SoundProfilePreset.BALANCED_NIGHT.dialogueClarityDb,
    val trebleSoftenDb: Int = SoundProfilePreset.BALANCED_NIGHT.trebleSoftenDb,
    val compressionStrengthId: String = SoundProfilePreset.BALANCED_NIGHT.compression.id,
    val limiterCeilingDb: Int = SoundProfilePreset.BALANCED_NIGHT.limiterCeilingDb,
    val makeupGainDb: Int = SoundProfilePreset.BALANCED_NIGHT.makeupGainDb,
    val calmNarrowSoundstage: Boolean = SoundProfilePreset.BALANCED_NIGHT.narrowSoundstage,
    val sleepWhisperVolumePercent: Int = DEFAULT_SLEEP_WHISPER_VOLUME_PERCENT,
    val sleepNoiseModeId: String = SleepNoiseMode.SOFT_RAIN.id,
    val sleepNoiseLevelPercent: Int = DEFAULT_SLEEP_NOISE_LEVEL_PERCENT,

    /** TV: a page on the home network where a phone can change these settings. */
    val phoneRemoteEnabled: Boolean = false,
    val phoneRemoteCode: String = "",

    /** False shows only the everyday controls. Hidden settings keep working. */
    val advancedMode: Boolean = false,
    val savedLooks: List<SavedLook> = emptyList(),

    // True on phones and tablets: volume changes are opt-in and the schedule has a single start time.
    val isHandheld: Boolean = false,
) {
    /** The app decides when the filter is on; the main switch then only overrides it for a while. */
    val isAutomatic: Boolean get() = scheduleEnabled || darkRoomEnabled

    /** Clearer voices and less boom while the filter is on. */
    val nightSoundEnabled: Boolean get() = if (autoModeEnabled) autoNightSoundEnabled else dialogueBoostEnabled

    /** The night and the sleep timer may turn the volume down. */
    val lowerVolumeEnabled: Boolean get() = autoVolumeDriftEnabled

    val autoLevel: AutoLevel get() = AutoLevel.fromId(autoLevelId)

    /** Dim and warmth of a full night, whoever chose them. */
    val nightLevels: Pair<Int, Int>
        get() {
            val preset = NightPreset.fromId(selectedNightPresetId)
            return when {
                autoModeEnabled -> autoLevel.dimPercent to autoLevel.warmthPercent
                preset == NightPreset.CUSTOM -> customDimPercent to customWarmthPercent
                else -> preset.dimPercent to preset.warmthPercent
            }
        }

    /** Dim and warmth while the filter is simply switched on, without a schedule. */
    val manualLevels: Pair<Int, Int>
        get() = if (autoModeEnabled) nightLevels else dimPercent to warmthPercent

    val scheduleRepeat: ScheduleRepeat get() = ScheduleRepeat.fromId(scheduleRepeatId)

    /** The hours of the night that starts on [day]. Sunset schedules run every night and don't use this. */
    fun nightPlan(day: DayOfWeek): NightPlan {
        val everyNight = NightPlan(true, nightStartMinutes, dayStartMinutes)
        return when (scheduleRepeat) {
            ScheduleRepeat.EVERY_NIGHT -> everyNight
            ScheduleRepeat.WEEKDAYS_AND_WEEKEND -> if (day.isWeekendNight) {
                NightPlan(true, weekendStartMinutes ?: nightStartMinutes, weekendEndMinutes ?: dayStartMinutes)
            } else {
                everyNight
            }
            ScheduleRepeat.PICK_NIGHTS -> nightPicks?.getOrNull(day.ordinal) ?: everyNight
        }
    }

    companion object {
        const val MAX_DIM_PERCENT = 80
        /** How much darker the sleep timer makes the picture by the time it ends. */
        const val TIMER_EXTRA_DIM_PERCENT = 25
        const val MAX_WARMTH_PERCENT = 100
        const val MAX_ANTI_FLASH_PERCENT = 40
        const val MAX_EDGE_VIGNETTE_PERCENT = 50
        const val MAX_HDR_EXTRA_DIM_PERCENT = 25
        const val MAX_TN_VERTICAL_COMP_PERCENT = 30
        const val MIN_SOLAR_OFFSET_MINUTES = -60
        const val MAX_SOLAR_OFFSET_MINUTES = 60
        const val MIN_SYSTEM_BRIGHTNESS_PERCENT = 5
        const val MAX_SYSTEM_BRIGHTNESS_PERCENT = 100

        const val MIN_NIGHT_VOLUME_PERCENT = 5
        const val MAX_NIGHT_VOLUME_PERCENT = 60
        const val MIN_SLEEP_WHISPER_VOLUME_PERCENT = 3
        const val MAX_SLEEP_WHISPER_VOLUME_PERCENT = 30

        const val MIN_SUB_BASS_DB = -15
        const val MAX_SUB_BASS_DB = 3
        const val MIN_LOW_MID_DB = -8
        const val MAX_LOW_MID_DB = 4
        const val MIN_DIALOGUE_DB = 0
        const val MAX_DIALOGUE_DB = 8
        const val MIN_TREBLE_DB = -12
        const val MAX_TREBLE_DB = 2
        const val MIN_LIMITER_DB = -12
        const val MAX_LIMITER_DB = -1
        const val MIN_MAKEUP_DB = 0
        const val MAX_MAKEUP_DB = 8

        const val MIN_NOISE_LEVEL_PERCENT = 5
        const val MAX_NOISE_LEVEL_PERCENT = 60

        const val DEFAULT_EVENING_START_MINUTES = 20 * 60        // 8:00 PM
        const val DEFAULT_NIGHT_START_MINUTES = 22 * 60 + 30    // 10:30 PM
        const val DEFAULT_DAY_START_MINUTES = 7 * 60            // 7:00 AM
        const val DEFAULT_FADE_DURATION_MINUTES = 15
        const val DEFAULT_NIGHT_VOLUME_PERCENT = 30
        const val DEFAULT_DRIFT_DURATION_MINUTES = 60
        const val DEFAULT_ANTI_FLASH_PERCENT = 15
        const val DEFAULT_EDGE_VIGNETTE_PERCENT = 15
        const val DEFAULT_HDR_EXTRA_DIM_PERCENT = 12
        const val DEFAULT_TN_VERTICAL_COMP_PERCENT = 16
        const val DEFAULT_SYSTEM_BRIGHTNESS_PERCENT = 20
        const val DEFAULT_SLEEP_WHISPER_VOLUME_PERCENT = 9
        const val DEFAULT_SLEEP_NOISE_LEVEL_PERCENT = 15

        /** Phones start with everything off. Dim and warmth are only the levels the main switch will use. */
        fun handheldDefaults(): AppSettings = AppSettings(
            selectedPresetId = NightPreset.CUSTOM.id,
            dimPercent = 30,
            warmthPercent = 40,
            customDimPercent = 30,
            customWarmthPercent = 40,
            eveningStageEnabled = false,
            selectedNightPresetId = NightPreset.CUSTOM.id,
            nightVolumePercent = MAX_NIGHT_VOLUME_PERCENT,
            dialogueBoostEnabled = false,
            autoModeEnabled = false,
            autoSmartSensorsAndHdrEnabled = false,
            autoNightSoundEnabled = false,
            autoVolumeDriftEnabled = false,
            autoAmbientBedEnabled = false,
            darkClockOnCurtain = false,
            panelNightOptimizationEnabled = false,
            antiFlashSoftenerPercent = 0,
            edgeVignettePercent = 0,
            hdrExtraDimPercent = 0,
            ambientLightAutoBoostEnabled = false,
            sleepNoiseModeId = SleepNoiseMode.OFF.id,
            isHandheld = true,
        )

        val FADE_DURATION_OPTIONS = listOf(0, 5, 15, 30)
        const val DEFAULT_WAKE_FADE_MINUTES = 30
        val WAKE_FADE_OPTIONS = listOf(0, 15, 30, 60)
        val DRIFT_DURATION_OPTIONS = listOf(0, 30, 60, 90, 120)
        const val MAX_DRIFT_DURATION_MINUTES = 240
        const val DRIFT_EXTEND_MINUTES = 15
    }
}

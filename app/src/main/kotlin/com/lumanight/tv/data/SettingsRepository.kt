package com.lumanight.tv.data

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lumanight.tv.capabilities.isTvDevice
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.AutoLevel
import com.lumanight.tv.model.CompressionStrength
import com.lumanight.tv.model.DriftEndAction
import com.lumanight.tv.model.DspAttachMode
import com.lumanight.tv.model.NightPicks
import com.lumanight.tv.model.NightPlan
import com.lumanight.tv.model.SavedLook
import com.lumanight.tv.model.SavedLooks
import com.lumanight.tv.model.ScheduleRepeat
import com.lumanight.tv.model.SleepNoiseMode
import com.lumanight.tv.model.SoundProfilePreset
import com.lumanight.tv.scheduler.ManualOverride
import com.lumanight.tv.scheduler.ScheduleCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lumanight_settings",
    produceMigrations = { context -> listOf(OldSettingsMigration(isTv = context.isTvDevice())) },
)

/**
 * 1.4.0 replaced the sleep styles with Auto 1, 2 and 3: a TV that used a style gets the gentle level and waits for the
 * night instead of staying on all day. 1.5.0 dropped the colors: "no color" is now simply no warmth.
 */
internal class OldSettingsMigration(private val isTv: Boolean) : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        (currentData[SettingsRepository.Keys.SETTINGS_VERSION] ?: 0) < VERSION

    override suspend fun migrate(currentData: Preferences): Preferences {
        val prefs = currentData.toMutablePreferences()
        val keys = SettingsRepository.Keys
        val before = currentData[keys.SETTINGS_VERSION] ?: 0
        prefs[keys.SETTINGS_VERSION] = VERSION
        if (currentData.asMap().isEmpty()) return prefs

        if (before < 2 && isTv) leaveSleepStyle(prefs)
        if (prefs[stringPreferencesKey("color_spectrum_mode_id")] == "neutral_dim") prefs[keys.WARMTH_PERCENT] = 0
        if (before < 5) updateReadyMadeChoices(prefs, before)
        return prefs
    }

    /**
     * 1.6.0 made every strength softer and 1.9.0 stopped tinting. The sound styles changed as well, so their old stored
     * values must go. Levels and sounds that a person mixed themselves stay as they are.
     */
    private fun updateReadyMadeChoices(prefs: MutablePreferences, before: Int) {
        val keys = SettingsRepository.Keys
        val readyMade = if (before < 4) listOf(10 to 25, 20 to 35, 32 to 45) else listOf(5 to 15, 10 to 25, 20 to 35)
        readyMade.zip(AutoLevel.entries).toMap()[prefs[keys.DIM_PERCENT] to prefs[keys.WARMTH_PERCENT]]?.let {
            prefs[keys.DIM_PERCENT] = it.dimPercent
            prefs[keys.WARMTH_PERCENT] = it.warmthPercent
        }
        val softerVolume = mapOf(30 to AutoLevel.GENTLE, 22 to AutoLevel.MEDIUM, 15 to AutoLevel.STRONG)
        if (isTv && before < 4) softerVolume[prefs[keys.NIGHT_VOLUME_PERCENT]]?.let { prefs[keys.NIGHT_VOLUME_PERCENT] = it.nightVolumePercent }
        val style = SoundProfilePreset.fromId(prefs[keys.SOUND_PROFILE_PRESET_ID] ?: SoundProfilePreset.BALANCED_NIGHT.id)
        if (style != SoundProfilePreset.CUSTOM_DSP) SettingsRepository.writeSoundValues(prefs, style)
    }

    private fun leaveSleepStyle(prefs: MutablePreferences) {
        val keys = SettingsRepository.Keys
        prefs.remove(keys.DSP_ATTACH_MODE_ID) // lost its switch, so an old choice could never be undone
        if (prefs[keys.AUTO_MODE_ENABLED] == false) return
        prefs[keys.AUTO_LEVEL_ID] = AutoLevel.GENTLE.id
        prefs[keys.NIGHT_VOLUME_PERCENT] = AutoLevel.GENTLE.nightVolumePercent
        prefs.remove(keys.AUTO_AMBIENT_BED_ENABLED)
        prefs.remove(keys.SLEEP_NOISE_MODE_ID)
        prefs.remove(keys.SLEEP_NOISE_LEVEL_PERCENT)
        if (prefs[keys.FILTER_ENABLED] == true) {
            prefs[keys.FILTER_ENABLED] = false
            prefs[keys.SCHEDULE_ENABLED] = true
        }
    }

    override suspend fun cleanUp() = Unit

    private companion object {
        const val VERSION = 5
    }
}

/**
 * DataStore-backed persistence for all LumaNight TV preferences.
 */
class SettingsRepository(private val context: Context) {

    private val defaults = if (context.isTvDevice()) AppSettings() else AppSettings.handheldDefaults()

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map(::read)

    private fun read(prefs: Preferences): AppSettings =
        AppSettings(
            isHandheld = defaults.isHandheld,
            filterEnabled = prefs[Keys.FILTER_ENABLED] ?: false,
            extraDimEnabled = prefs[Keys.EXTRA_DIM_ENABLED] ?: false,
            extraDimTurnedFilterOn = prefs[Keys.EXTRA_DIM_TURNED_FILTER_ON] ?: false,
            outsideUntilEpochMillis = prefs[Keys.OUTSIDE_UNTIL_EPOCH_MILLIS] ?: 0L,
            outsideMinutes = prefs[Keys.OUTSIDE_MINUTES] ?: AppSettings.DEFAULT_OUTSIDE_MINUTES,
            lastAutoWasDarkRoom = prefs[Keys.LAST_AUTO_WAS_DARK_ROOM] ?: false,
            dimPercent = (prefs[Keys.DIM_PERCENT] ?: defaults.dimPercent)
                .coerceIn(0, AppSettings.MAX_DIM_PERCENT),
            warmthPercent = (prefs[Keys.WARMTH_PERCENT] ?: defaults.warmthPercent)
                .coerceIn(0, AppSettings.MAX_WARMTH_PERCENT),
            scheduleEnabled = prefs[Keys.SCHEDULE_ENABLED] ?: false,
            overrideOn = prefs[Keys.OVERRIDE_ON] ?: false,
            overrideUntilEpochMillis = prefs[Keys.OVERRIDE_UNTIL_EPOCH_MILLIS] ?: 0L,
            darkRoomEnabled = prefs[Keys.DARK_ROOM_ENABLED] ?: false,
            eveningStageEnabled = prefs[Keys.EVENING_STAGE_ENABLED] ?: defaults.eveningStageEnabled,
            eveningStartMinutes = ScheduleCalculator.normalizeMinutes(
                prefs[Keys.EVENING_START_MINUTES] ?: AppSettings.DEFAULT_EVENING_START_MINUTES,
            ),
            nightStartMinutes = ScheduleCalculator.normalizeMinutes(
                prefs[Keys.NIGHT_START_MINUTES] ?: AppSettings.DEFAULT_NIGHT_START_MINUTES,
            ),
            dayStartMinutes = ScheduleCalculator.normalizeMinutes(
                prefs[Keys.DAY_START_MINUTES] ?: AppSettings.DEFAULT_DAY_START_MINUTES,
            ),
            scheduleRepeatId = prefs[Keys.SCHEDULE_REPEAT_ID] ?: ScheduleRepeat.EVERY_NIGHT.id,
            weekendStartMinutes = prefs[Keys.WEEKEND_START_MINUTES]?.let(ScheduleCalculator::normalizeMinutes),
            weekendEndMinutes = prefs[Keys.WEEKEND_END_MINUTES]?.let(ScheduleCalculator::normalizeMinutes),
            nightPicks = NightPicks.decode(prefs[Keys.NIGHT_PICKS]),
            wakeFadeMinutes = prefs[Keys.WAKE_FADE_MINUTES] ?: 0,
            phoneRemoteEnabled = prefs[Keys.PHONE_REMOTE_ENABLED] ?: false,
            phoneRemoteCode = prefs[Keys.PHONE_REMOTE_CODE] ?: "",
            advancedMode = prefs[Keys.ADVANCED_MODE] ?: false,
            savedLooks = SavedLooks.decode(prefs[Keys.SAVED_LOOKS]),
            fadeDurationMinutes = prefs[Keys.FADE_DURATION_MINUTES] ?: AppSettings.DEFAULT_FADE_DURATION_MINUTES,
            nightVolumePercent = (prefs[Keys.NIGHT_VOLUME_PERCENT] ?: defaults.nightVolumePercent)
                .coerceIn(AppSettings.MIN_NIGHT_VOLUME_PERCENT, AppSettings.MAX_NIGHT_VOLUME_PERCENT),
            dialogueBoostEnabled = prefs[Keys.DIALOGUE_BOOST_ENABLED] ?: defaults.dialogueBoostEnabled,
            hasAcceptedOverlayDisclosure = prefs[Keys.OVERLAY_DISCLOSURE_ACCEPTED] ?: false,
            lastAutoPhaseApplied = prefs[Keys.LAST_AUTO_PHASE_APPLIED] ?: "",

            // Auto Sleep Mode
            autoModeEnabled = prefs[Keys.AUTO_MODE_ENABLED] ?: defaults.autoModeEnabled,
            autoLevelId = prefs[Keys.AUTO_LEVEL_ID] ?: AutoLevel.GENTLE.id,
            autoNightSoundEnabled = prefs[Keys.AUTO_NIGHT_SOUND_ENABLED] ?: defaults.autoNightSoundEnabled,
            autoVolumeDriftEnabled = prefs[Keys.AUTO_VOLUME_DRIFT_ENABLED] ?: defaults.autoVolumeDriftEnabled,
            autoAmbientBedEnabled = prefs[Keys.AUTO_AMBIENT_BED_ENABLED] ?: defaults.autoAmbientBedEnabled,

            // Sleep Drift Timer
            driftDurationMinutes = prefs[Keys.DRIFT_DURATION_MINUTES] ?: AppSettings.DEFAULT_DRIFT_DURATION_MINUTES,
            driftStartEpochMillis = prefs[Keys.DRIFT_START_EPOCH_MILLIS] ?: 0L,
            driftEndActionId = prefs[Keys.DRIFT_END_ACTION_ID] ?: DriftEndAction.KEEP_PLAYING_WHISPER.id,
            darkClockOnCurtain = prefs[Keys.DARK_CLOCK_ON_CURTAIN] ?: defaults.darkClockOnCurtain,
            driftCompletedHandled = prefs[Keys.DRIFT_COMPLETED_HANDLED] ?: false,
            timerTurnedFilterOn = prefs[Keys.TIMER_TURNED_FILTER_ON] ?: false,

            // Solar Schedule
            useSolarSchedule = prefs[Keys.USE_SOLAR_SCHEDULE] ?: false,
            solarSunsetOffsetMinutes = (prefs[Keys.SOLAR_SUNSET_OFFSET_MINUTES] ?: 0)
                .coerceIn(AppSettings.MIN_SOLAR_OFFSET_MINUTES, AppSettings.MAX_SOLAR_OFFSET_MINUTES),

            systemBrightnessSyncEnabled = prefs[Keys.SYSTEM_BRIGHTNESS_SYNC_ENABLED] ?: false,
            systemBrightnessPercent = (prefs[Keys.SYSTEM_BRIGHTNESS_PERCENT] ?: AppSettings.DEFAULT_SYSTEM_BRIGHTNESS_PERCENT)
                .coerceIn(AppSettings.MIN_SYSTEM_BRIGHTNESS_PERCENT, AppSettings.MAX_SYSTEM_BRIGHTNESS_PERCENT),

            // Advanced Sound
            soundProfilePresetId = prefs[Keys.SOUND_PROFILE_PRESET_ID] ?: defaults.soundProfilePresetId,
            dspAttachModeId = prefs[Keys.DSP_ATTACH_MODE_ID] ?: DspAttachMode.AUTO.id,
            subBassCutDb = (prefs[Keys.SUB_BASS_CUT_DB] ?: defaults.subBassCutDb)
                .coerceIn(AppSettings.MIN_SUB_BASS_DB, AppSettings.MAX_SUB_BASS_DB),
            lowMidDb = (prefs[Keys.LOW_MID_DB] ?: defaults.lowMidDb)
                .coerceIn(AppSettings.MIN_LOW_MID_DB, AppSettings.MAX_LOW_MID_DB),
            dialogueClarityDb = (prefs[Keys.DIALOGUE_CLARITY_DB] ?: defaults.dialogueClarityDb)
                .coerceIn(AppSettings.MIN_DIALOGUE_DB, AppSettings.MAX_DIALOGUE_DB),
            trebleSoftenDb = (prefs[Keys.TREBLE_SOFTEN_DB] ?: defaults.trebleSoftenDb)
                .coerceIn(AppSettings.MIN_TREBLE_DB, AppSettings.MAX_TREBLE_DB),
            compressionStrengthId = prefs[Keys.COMPRESSION_STRENGTH_ID] ?: defaults.compressionStrengthId,
            limiterCeilingDb = (prefs[Keys.LIMITER_CEILING_DB] ?: defaults.limiterCeilingDb)
                .coerceIn(AppSettings.MIN_LIMITER_DB, AppSettings.MAX_LIMITER_DB),
            makeupGainDb = (prefs[Keys.MAKEUP_GAIN_DB] ?: defaults.makeupGainDb)
                .coerceIn(AppSettings.MIN_MAKEUP_DB, AppSettings.MAX_MAKEUP_DB),
            calmNarrowSoundstage = prefs[Keys.CALM_NARROW_SOUNDSTAGE] ?: defaults.calmNarrowSoundstage,
            sleepWhisperVolumePercent = (prefs[Keys.SLEEP_WHISPER_VOLUME_PERCENT] ?: AppSettings.DEFAULT_SLEEP_WHISPER_VOLUME_PERCENT)
                .coerceIn(AppSettings.MIN_SLEEP_WHISPER_VOLUME_PERCENT, AppSettings.MAX_SLEEP_WHISPER_VOLUME_PERCENT),
            sleepNoiseModeId = prefs[Keys.SLEEP_NOISE_MODE_ID] ?: defaults.sleepNoiseModeId,
            sleepNoiseLevelPercent = (prefs[Keys.SLEEP_NOISE_LEVEL_PERCENT] ?: AppSettings.DEFAULT_SLEEP_NOISE_LEVEL_PERCENT)
                .coerceIn(AppSettings.MIN_NOISE_LEVEL_PERCENT, AppSettings.MAX_NOISE_LEVEL_PERCENT),
        )

    /** Sets the person's own level in one write, so the screen goes straight there. Display only, never audio. */
    suspend fun setLevels(dimPercent: Int? = null, warmthPercent: Int? = null, turnOn: Boolean = false) {
        context.settingsDataStore.edit { prefs ->
            // Changing one value keeps the other as it is on screen, also when leaving Auto 1, 2 or 3 on a TV.
            val before = read(prefs)
            val (dim, warmth) = before.levels
            if (before.autoModeEnabled) prefs[Keys.DIALOGUE_BOOST_ENABLED] = before.autoNightSoundEnabled
            prefs[Keys.AUTO_MODE_ENABLED] = false
            prefs[Keys.DIM_PERCENT] = (dimPercent ?: dim).coerceIn(0, AppSettings.MAX_DIM_PERCENT)
            prefs[Keys.WARMTH_PERCENT] = (warmthPercent ?: warmth).coerceIn(0, AppSettings.MAX_WARMTH_PERCENT)
            if (turnOn) prefs[Keys.FILTER_ENABLED] = true
        }
    }

    suspend fun saveLook(look: SavedLook) {
        val name = SavedLooks.cleanName(look.name)
        if (name.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            val others = read(prefs).savedLooks.filterNot { it.name.equals(name, ignoreCase = true) }
            if (others.size < SavedLooks.MAX_COUNT) {
                prefs[Keys.SAVED_LOOKS] = SavedLooks.encode(others + look.copy(name = name))
            }
        }
    }

    suspend fun removeLook(name: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SAVED_LOOKS] = SavedLooks.encode(read(prefs).savedLooks.filterNot { it.name == name })
        }
    }

    suspend fun setAdvancedMode(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.ADVANCED_MODE] = enabled }
    }

    /** Switching never changes tonight by itself: the new choice starts out with the hours already in use. */
    suspend fun setScheduleRepeat(repeat: ScheduleRepeat) {
        context.settingsDataStore.edit { prefs ->
            val before = read(prefs)
            if (repeat == ScheduleRepeat.WEEKDAYS_AND_WEEKEND) {
                prefs[Keys.WEEKEND_START_MINUTES] = before.weekendStartMinutes ?: before.nightStartMinutes
                prefs[Keys.WEEKEND_END_MINUTES] = before.weekendEndMinutes ?: before.dayStartMinutes
            }
            if (repeat == ScheduleRepeat.PICK_NIGHTS && before.nightPicks == null) {
                prefs[Keys.NIGHT_PICKS] = NightPicks.encode(DayOfWeek.entries.map(before::nightPlan))
            }
            prefs[Keys.SCHEDULE_REPEAT_ID] = repeat.id
            clearOverride(prefs)
        }
    }

    suspend fun setWeekendHours(startMinutes: Int, endMinutes: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.WEEKEND_START_MINUTES] = ScheduleCalculator.normalizeMinutes(startMinutes)
            prefs[Keys.WEEKEND_END_MINUTES] = ScheduleCalculator.normalizeMinutes(endMinutes)
            clearOverride(prefs)
        }
    }

    suspend fun setPickedNight(day: DayOfWeek, plan: NightPlan) {
        context.settingsDataStore.edit { prefs ->
            val nights = DayOfWeek.entries.map(read(prefs)::nightPlan).toMutableList()
            nights[day.ordinal] = plan.copy(
                startMinutes = ScheduleCalculator.normalizeMinutes(plan.startMinutes),
                endMinutes = ScheduleCalculator.normalizeMinutes(plan.endMinutes),
            )
            prefs[Keys.NIGHT_PICKS] = NightPicks.encode(nights)
            clearOverride(prefs)
        }
    }

    suspend fun setWakeFadeMinutes(minutes: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.WAKE_FADE_MINUTES] = if (minutes in AppSettings.WAKE_FADE_OPTIONS) minutes else 0
        }
    }

    /** Manual on/off while the app is in charge. Switching off also ends the sleep timer. */
    suspend fun setManualOverride(override: ManualOverride, stopTimer: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.OVERRIDE_ON] = override.on
            prefs[Keys.OVERRIDE_UNTIL_EPOCH_MILLIS] = override.untilEpochMillis
            if (stopTimer) {
                endTimer(prefs)
            }
        }
    }

    /** "On when the room is dark" replaces the nightly schedule. */
    suspend fun setDarkRoomEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DARK_ROOM_ENABLED] = enabled
            if (enabled) {
                prefs[Keys.SCHEDULE_ENABLED] = false
                prefs[Keys.LAST_AUTO_WAS_DARK_ROOM] = true
            }
            clearOverride(prefs)
        }
    }

    suspend fun extendSleepDrift(extraMinutes: Int) {
        context.settingsDataStore.edit { prefs ->
            if ((prefs[Keys.DRIFT_START_EPOCH_MILLIS] ?: 0L) > 0L) {
                val current = prefs[Keys.DRIFT_DURATION_MINUTES] ?: AppSettings.DEFAULT_DRIFT_DURATION_MINUTES
                prefs[Keys.DRIFT_DURATION_MINUTES] =
                    (current + extraMinutes).coerceAtMost(AppSettings.MAX_DRIFT_DURATION_MINUTES)
            }
        }
    }

    private fun clearOverride(prefs: MutablePreferences) {
        prefs[Keys.OVERRIDE_UNTIL_EPOCH_MILLIS] = 0L
    }

    suspend fun setExtraDim(enabled: Boolean, turnedFilterOn: Boolean = false) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.EXTRA_DIM_ENABLED] = enabled
            prefs[Keys.EXTRA_DIM_TURNED_FILTER_ON] = enabled && turnedFilterOn
        }
    }

    /** 0 ends it. */
    suspend fun setOutsideUntil(epochMillis: Long) {
        context.settingsDataStore.edit { it[Keys.OUTSIDE_UNTIL_EPOCH_MILLIS] = epochMillis }
    }

    suspend fun setOutsideMinutes(minutes: Int) {
        context.settingsDataStore.edit { it[Keys.OUTSIDE_MINUTES] = minutes }
    }

    suspend fun setFilterEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.FILTER_ENABLED] = enabled
            if (!enabled) {
                endTimer(prefs)
                prefs[Keys.EXTRA_DIM_ENABLED] = false
            }
        }
    }

    /** How strong the filter is. Doesn't switch anything on. */
    suspend fun setAutoLevel(level: AutoLevel) {
        if (defaults.isHandheld) return setLevels(level.dimPercent, level.warmthPercent)
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AUTO_MODE_ENABLED] = true
            prefs[Keys.AUTO_LEVEL_ID] = level.id
            prefs[Keys.NIGHT_VOLUME_PERCENT] = level.nightVolumePercent
        }
    }

    /** Switching on always asks for a new code, so an old one can't be used again. */
    suspend fun setPhoneRemote(enabled: Boolean, code: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.PHONE_REMOTE_ENABLED] = enabled
            prefs[Keys.PHONE_REMOTE_CODE] = if (enabled) code else ""
        }
    }

    suspend fun setAutoNightSoundEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AUTO_NIGHT_SOUND_ENABLED] = enabled
            prefs[Keys.DIALOGUE_BOOST_ENABLED] = enabled
        }
    }

    suspend fun setAutoVolumeDriftEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AUTO_VOLUME_DRIFT_ENABLED] = enabled
        }
    }

    suspend fun startSleepDrift(durationMinutes: Int, nowEpochMillis: Long, turnedFilterOn: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DRIFT_DURATION_MINUTES] = durationMinutes
            prefs[Keys.DRIFT_START_EPOCH_MILLIS] = nowEpochMillis
            prefs[Keys.DRIFT_COMPLETED_HANDLED] = false
            prefs[Keys.TIMER_TURNED_FILTER_ON] = turnedFilterOn
            prefs[Keys.FILTER_ENABLED] = true
        }
    }

    suspend fun cancelSleepDrift() {
        context.settingsDataStore.edit(::endTimer)
    }

    private fun endTimer(prefs: MutablePreferences) {
        prefs[Keys.DRIFT_START_EPOCH_MILLIS] = 0L
        prefs[Keys.DRIFT_COMPLETED_HANDLED] = false
        prefs[Keys.TIMER_TURNED_FILTER_ON] = false
    }

    suspend fun markDriftCompletedHandled(handled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DRIFT_COMPLETED_HANDLED] = handled
        }
    }

    suspend fun setDriftEndAction(action: DriftEndAction) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DRIFT_END_ACTION_ID] = action.id
        }
    }

    suspend fun setDarkClockOnCurtain(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DARK_CLOCK_ON_CURTAIN] = enabled
        }
    }

    suspend fun setUseSolarSchedule(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.USE_SOLAR_SCHEDULE] = enabled
            clearOverride(prefs)
        }
    }

    suspend fun setSolarSunsetOffsetMinutes(offsetMinutes: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SOLAR_SUNSET_OFFSET_MINUTES] = offsetMinutes.coerceIn(
                AppSettings.MIN_SOLAR_OFFSET_MINUTES,
                AppSettings.MAX_SOLAR_OFFSET_MINUTES,
            )
        }
    }

    suspend fun setSystemBrightnessSyncEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SYSTEM_BRIGHTNESS_SYNC_ENABLED] = enabled
        }
    }

    suspend fun setSystemBrightnessPercent(percent: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SYSTEM_BRIGHTNESS_PERCENT] = percent.coerceIn(
                AppSettings.MIN_SYSTEM_BRIGHTNESS_PERCENT,
                AppSettings.MAX_SYSTEM_BRIGHTNESS_PERCENT,
            )
        }
    }

    suspend fun setScheduleEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SCHEDULE_ENABLED] = enabled
            if (enabled) {
                prefs[Keys.DARK_ROOM_ENABLED] = false
                prefs[Keys.LAST_AUTO_WAS_DARK_ROOM] = false
            }
            clearOverride(prefs)
            if (!enabled) {
                prefs[Keys.LAST_AUTO_PHASE_APPLIED] = ""
            }
        }
    }

    suspend fun setEveningStageEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.EVENING_STAGE_ENABLED] = enabled
        }
    }

    suspend fun setEveningStartMinutes(minutes: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.EVENING_START_MINUTES] = ScheduleCalculator.normalizeMinutes(minutes)
            clearOverride(prefs)
        }
    }

    suspend fun setNightStartMinutes(minutes: Int) {
        context.settingsDataStore.edit { prefs ->
            val before = read(prefs)
            if (before.scheduleRepeat != ScheduleRepeat.EVERY_NIGHT) {
                // The evening stage is a head start there, shared by all nights, so it moves along.
                prefs[Keys.EVENING_START_MINUTES] =
                    ScheduleCalculator.normalizeMinutes(minutes - ScheduleCalculator.eveningLeadMinutes(before))
            }
            prefs[Keys.NIGHT_START_MINUTES] = ScheduleCalculator.normalizeMinutes(minutes)
            clearOverride(prefs)
        }
    }

    suspend fun setDayStartMinutes(minutes: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DAY_START_MINUTES] = ScheduleCalculator.normalizeMinutes(minutes)
            clearOverride(prefs)
        }
    }

    suspend fun setFadeDurationMinutes(minutes: Int) {
        val valid = if (minutes in AppSettings.FADE_DURATION_OPTIONS) {
            minutes
        } else {
            AppSettings.DEFAULT_FADE_DURATION_MINUTES
        }
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.FADE_DURATION_MINUTES] = valid
        }
    }

    suspend fun setNightVolumePercent(percent: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.NIGHT_VOLUME_PERCENT] = percent.coerceIn(
                AppSettings.MIN_NIGHT_VOLUME_PERCENT,
                AppSettings.MAX_NIGHT_VOLUME_PERCENT,
            )
        }
    }

    suspend fun applySoundProfilePreset(preset: SoundProfilePreset) {
        context.settingsDataStore.edit { prefs ->
            writeSoundProfile(prefs, preset)
        }
    }

    suspend fun setSleepWhisperVolumePercent(percent: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SLEEP_WHISPER_VOLUME_PERCENT] = percent.coerceIn(
                AppSettings.MIN_SLEEP_WHISPER_VOLUME_PERCENT,
                AppSettings.MAX_SLEEP_WHISPER_VOLUME_PERCENT,
            )
        }
    }

    suspend fun setSleepNoiseMode(mode: SleepNoiseMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SLEEP_NOISE_MODE_ID] = mode.id
            prefs[Keys.AUTO_AMBIENT_BED_ENABLED] = mode != SleepNoiseMode.OFF
        }
    }

    suspend fun setSleepNoiseLevelPercent(percent: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SLEEP_NOISE_LEVEL_PERCENT] = percent.coerceIn(
                AppSettings.MIN_NOISE_LEVEL_PERCENT,
                AppSettings.MAX_NOISE_LEVEL_PERCENT,
            )
        }
    }

    suspend fun setOverlayDisclosureAccepted(accepted: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.OVERLAY_DISCLOSURE_ACCEPTED] = accepted
        }
    }

    suspend fun setLastAutoPhaseApplied(phaseName: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LAST_AUTO_PHASE_APPLIED] = phaseName
        }
    }

    private fun writeSoundProfile(prefs: MutablePreferences, preset: SoundProfilePreset) {
        prefs[Keys.SOUND_PROFILE_PRESET_ID] = preset.id
        if (preset != SoundProfilePreset.CUSTOM_DSP) {
            writeSoundValues(prefs, preset)
            prefs[Keys.DIALOGUE_BOOST_ENABLED] = true
            prefs[Keys.AUTO_NIGHT_SOUND_ENABLED] = true
        }
    }

    internal companion object {
        fun writeSoundValues(prefs: MutablePreferences, preset: SoundProfilePreset) {
            prefs[Keys.SUB_BASS_CUT_DB] = preset.subBassCutDb
            prefs[Keys.LOW_MID_DB] = preset.lowMidDb
            prefs[Keys.DIALOGUE_CLARITY_DB] = preset.dialogueClarityDb
            prefs[Keys.TREBLE_SOFTEN_DB] = preset.trebleSoftenDb
            prefs[Keys.COMPRESSION_STRENGTH_ID] = preset.compression.id
            prefs[Keys.LIMITER_CEILING_DB] = preset.limiterCeilingDb
            prefs[Keys.MAKEUP_GAIN_DB] = preset.makeupGainDb
            prefs[Keys.CALM_NARROW_SOUNDSTAGE] = preset.narrowSoundstage
        }
    }

    internal object Keys {
        val SETTINGS_VERSION = intPreferencesKey("settings_version")
        val AUTO_LEVEL_ID = stringPreferencesKey("auto_level_id")
        val PHONE_REMOTE_ENABLED = booleanPreferencesKey("phone_remote_enabled")
        val PHONE_REMOTE_CODE = stringPreferencesKey("phone_remote_code")
        val FILTER_ENABLED = booleanPreferencesKey("filter_enabled")
        val EXTRA_DIM_ENABLED = booleanPreferencesKey("extra_dim_enabled")
        val EXTRA_DIM_TURNED_FILTER_ON = booleanPreferencesKey("extra_dim_turned_filter_on")
        val OUTSIDE_UNTIL_EPOCH_MILLIS = longPreferencesKey("outside_until_epoch_millis")
        val OUTSIDE_MINUTES = intPreferencesKey("outside_minutes")
        val LAST_AUTO_WAS_DARK_ROOM = booleanPreferencesKey("last_auto_was_dark_room")
        val DIM_PERCENT = intPreferencesKey("dim_percent")
        val WARMTH_PERCENT = intPreferencesKey("warmth_percent")
        val SCHEDULE_ENABLED = booleanPreferencesKey("schedule_enabled")
        val OVERRIDE_ON = booleanPreferencesKey("override_on")
        val OVERRIDE_UNTIL_EPOCH_MILLIS = longPreferencesKey("override_until_epoch_millis")
        val DARK_ROOM_ENABLED = booleanPreferencesKey("dark_room_enabled")
        val SCHEDULE_REPEAT_ID = stringPreferencesKey("schedule_repeat_id")
        val WEEKEND_START_MINUTES = intPreferencesKey("weekend_start_minutes")
        val WEEKEND_END_MINUTES = intPreferencesKey("weekend_end_minutes")
        val NIGHT_PICKS = stringPreferencesKey("night_picks")
        val WAKE_FADE_MINUTES = intPreferencesKey("wake_fade_minutes")
        val ADVANCED_MODE = booleanPreferencesKey("advanced_mode")
        val SAVED_LOOKS = stringPreferencesKey("saved_looks")
        val EVENING_STAGE_ENABLED = booleanPreferencesKey("evening_stage_enabled")
        val EVENING_START_MINUTES = intPreferencesKey("evening_start_minutes")
        val NIGHT_START_MINUTES = intPreferencesKey("night_start_minutes")
        val DAY_START_MINUTES = intPreferencesKey("day_start_minutes")
        val FADE_DURATION_MINUTES = intPreferencesKey("fade_duration_minutes")
        val NIGHT_VOLUME_PERCENT = intPreferencesKey("night_volume_percent")
        val DIALOGUE_BOOST_ENABLED = booleanPreferencesKey("dialogue_boost_enabled")
        val OVERLAY_DISCLOSURE_ACCEPTED = booleanPreferencesKey("overlay_disclosure_accepted")
        val LAST_AUTO_PHASE_APPLIED = stringPreferencesKey("last_auto_phase_applied")

        val AUTO_MODE_ENABLED = booleanPreferencesKey("auto_mode_enabled")
        val AUTO_NIGHT_SOUND_ENABLED = booleanPreferencesKey("auto_night_sound_enabled")
        val AUTO_VOLUME_DRIFT_ENABLED = booleanPreferencesKey("auto_volume_drift_enabled")
        val AUTO_AMBIENT_BED_ENABLED = booleanPreferencesKey("auto_ambient_bed_enabled")

        val DRIFT_DURATION_MINUTES = intPreferencesKey("drift_duration_minutes")
        val DRIFT_START_EPOCH_MILLIS = longPreferencesKey("drift_start_epoch_millis")
        val DRIFT_END_ACTION_ID = stringPreferencesKey("drift_end_action_id")
        val DARK_CLOCK_ON_CURTAIN = booleanPreferencesKey("dark_clock_on_curtain")
        val DRIFT_COMPLETED_HANDLED = booleanPreferencesKey("drift_completed_handled")
        val TIMER_TURNED_FILTER_ON = booleanPreferencesKey("timer_turned_filter_on")

        val USE_SOLAR_SCHEDULE = booleanPreferencesKey("use_solar_schedule")
        val SOLAR_SUNSET_OFFSET_MINUTES = intPreferencesKey("solar_sunset_offset_minutes")

        val SYSTEM_BRIGHTNESS_SYNC_ENABLED = booleanPreferencesKey("system_brightness_sync_enabled")
        val SYSTEM_BRIGHTNESS_PERCENT = intPreferencesKey("system_brightness_percent")

        val SOUND_PROFILE_PRESET_ID = stringPreferencesKey("sound_profile_preset_id")
        val DSP_ATTACH_MODE_ID = stringPreferencesKey("dsp_attach_mode_id")
        val SUB_BASS_CUT_DB = intPreferencesKey("sub_bass_cut_db")
        val LOW_MID_DB = intPreferencesKey("low_mid_db")
        val DIALOGUE_CLARITY_DB = intPreferencesKey("dialogue_clarity_db")
        val TREBLE_SOFTEN_DB = intPreferencesKey("treble_soften_db")
        val COMPRESSION_STRENGTH_ID = stringPreferencesKey("compression_strength_id")
        val LIMITER_CEILING_DB = intPreferencesKey("limiter_ceiling_db")
        val MAKEUP_GAIN_DB = intPreferencesKey("makeup_gain_db")
        val CALM_NARROW_SOUNDSTAGE = booleanPreferencesKey("calm_narrow_soundstage")
        val SLEEP_WHISPER_VOLUME_PERCENT = intPreferencesKey("sleep_whisper_volume_percent")
        val SLEEP_NOISE_MODE_ID = stringPreferencesKey("sleep_noise_mode_id")
        val SLEEP_NOISE_LEVEL_PERCENT = intPreferencesKey("sleep_noise_level_percent")
    }
}

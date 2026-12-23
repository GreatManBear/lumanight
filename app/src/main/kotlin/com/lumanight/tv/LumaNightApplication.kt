package com.lumanight.tv

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import com.lumanight.tv.audio.NightAudioController
import com.lumanight.tv.audio.SleepSoundGenerator
import com.lumanight.tv.capabilities.TvCapabilityDetector
import com.lumanight.tv.capabilities.isTvDevice
import com.lumanight.tv.data.SettingsRepository
import com.lumanight.tv.engine.AutoSleepResolver
import com.lumanight.tv.engine.CapabilityFlags
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.AutoLevel
import com.lumanight.tv.model.NightPreset
import com.lumanight.tv.model.SleepNoiseMode
import com.lumanight.tv.overlay.ScreenFilterOverlayManager
import com.lumanight.tv.remote.PhoneRemote
import com.lumanight.tv.scheduler.NightScheduleManager
import com.lumanight.tv.scheduler.ScheduleCalculator
import com.lumanight.tv.scheduler.ScheduleEvaluation
import com.lumanight.tv.scheduler.SchedulePhase
import com.lumanight.tv.service.NightFilterService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

/**
 * Application entry point holding app-scoped singletons shared between UI, Service, and Receivers.
 */
class LumaNightApplication : Application() {
    val appScope: CoroutineScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(this) }
    val capabilityDetector: TvCapabilityDetector by lazy { TvCapabilityDetector(this) }
    val overlayManager: ScreenFilterOverlayManager by lazy { ScreenFilterOverlayManager(this) }
    val audioController: NightAudioController by lazy { NightAudioController(this) }
    val sleepSoundGenerator: SleepSoundGenerator by lazy { SleepSoundGenerator() }
    val scheduleManager: NightScheduleManager by lazy { NightScheduleManager(this) }

    private var previewJob: Job? = null
    private val previewState = MutableStateFlow<Preview?>(null)

    /** What is being tried out for a few seconds although the night hasn't started. */
    val preview: StateFlow<Preview?> = previewState

    override fun onCreate() {
        super.onCreate()
        if (isTvDevice()) PhoneRemote.follow(this)
    }

    /** What the filter should be doing right now: main switch, schedule, dark room and manual overrides combined. */
    fun evaluateNow(settings: AppSettings): ScheduleEvaluation = ScheduleCalculator.evaluateSchedule(
        now = ZonedDateTime.now(),
        settings = settings,
        roomIsDark = capabilityDetector.isRoomDarkFlow.value,
    )

    /**
     * The one way to switch the filter by hand (app, tile, notification, shortcuts). An automatic mode is only
     * overridden for now, so turning the filter off tonight doesn't cancel tomorrow.
     */
    suspend fun setFilterByHand(turnOn: Boolean) {
        val settings = settingsRepository.settingsFlow.first()
        if (settings.isAutomatic) {
            settingsRepository.setManualOverride(
                ScheduleCalculator.manualOverride(
                    turnOn = turnOn,
                    now = ZonedDateTime.now(),
                    settings = settings,
                    roomIsDark = capabilityDetector.isRoomDarkFlow.value,
                ),
                endTimer = !turnOn,
            )
        } else {
            settingsRepository.setFilterEnabled(turnOn)
        }
        scheduleManager.syncRuntimeState(settingsRepository.settingsFlow.first())
    }

    /** The one button on a TV: every night by itself, or not at all. */
    suspend fun setAutoNight(enabled: Boolean) {
        settingsRepository.setFilterEnabled(false)
        settingsRepository.setScheduleEnabled(enabled)
        scheduleManager.syncRuntimeState(settingsRepository.settingsFlow.first())
    }

    /**
     * Shows tonight's picture for a moment and then puts the normal one back. Does nothing while the filter is on,
     * because a change is visible already.
     */
    fun previewPicture() = startPreview(Preview.PICTURE) { settings ->
        val (dim, warmth) = settings.nightLevels
        overlayManager.applyResolved(
            AutoSleepResolver.resolveEffectiveState(
                settings = settings.copy(
                    filterEnabled = true,
                    scheduleEnabled = false,
                    darkRoomEnabled = false,
                    driftStartEpochMillis = 0L,
                    dimPercent = dim,
                    warmthPercent = warmth,
                ),
                scheduleEvaluation = ScheduleEvaluation(SchedulePhase.LATE_NIGHT, true, dim, warmth),
                capabilities = CapabilityFlags(
                    detectedPanelProfile = capabilityDetector.capabilitiesFlow.value.panelDetection.detectedProfile,
                ),
                nowEpochMillis = System.currentTimeMillis(),
            ),
        )
    }

    /** Plays the chosen sleep sound for a moment, so the sounds can be compared during the day. */
    fun previewSound() = startPreview(Preview.SOUND) { settings ->
        sleepSoundGenerator.update(SleepNoiseMode.fromId(settings.sleepNoiseModeId), settings.sleepNoiseLevelPercent)
    }

    private fun startPreview(kind: Preview, show: (AppSettings) -> Unit) {
        val replaced = previewState.value
        previewJob?.cancel()
        previewJob = appScope.launch {
            // A newer preview of the same kind takes over without a flash in between.
            if (replaced != null && replaced != kind) endPreview(replaced)
            val settings = settingsRepository.settingsFlow.first()
            if (evaluateNow(settings).effectiveEnabled || !overlayManager.hasOverlayPermission()) {
                endPreview(kind)
                return@launch
            }
            previewState.value = kind
            show(settings)
            delay(PREVIEW_MILLIS)
            endPreview(kind)
        }
    }

    private suspend fun endPreview(kind: Preview) {
        previewState.value = null
        if (evaluateNow(settingsRepository.settingsFlow.first()).effectiveEnabled) return
        when (kind) {
            Preview.PICTURE -> overlayManager.applyOverlay(enabled = false, dimPercent = 0, warmthPercent = 0)
            Preview.SOUND -> sleepSoundGenerator.update(SleepNoiseMode.OFF, 0)
        }
    }

    /** TV: picks Auto 1, 2 or 3 for the nights and shows it for a moment. */
    suspend fun chooseAutoLevel(level: AutoLevel) {
        settingsRepository.setAutoLevel(level)
        settingsChanged()
        previewPicture()
    }

    /** TV: sets the night's own dim or warmth and shows it for a moment. Doesn't switch the filter on. */
    suspend fun chooseNightLevels(dimPercent: Int? = null, warmthPercent: Int? = null) {
        leaveAutoLevel()
        dimPercent?.let { settingsRepository.setDimPercent(it, turnOn = false) }
        warmthPercent?.let { settingsRepository.setWarmthPercent(it, turnOn = false) }
        settingsChanged()
        previewPicture()
    }

    /** Fine-tuning by hand ends the automatic level, which would otherwise keep overruling the new value. */
    suspend fun leaveAutoLevel() {
        val settings = settingsRepository.settingsFlow.first()
        if (settings.autoModeEnabled) settingsRepository.leaveAutoMode(AutoSleepResolver.steadyLevels(settings))
    }

    suspend fun chooseSleepSound(mode: SleepNoiseMode) {
        settingsRepository.setSleepNoiseMode(mode)
        settingsChanged()
        if (isTvDevice()) previewSound()
    }

    /** Black picture, sound keeps playing. False if Android doesn't allow it yet. */
    fun showBlackScreen(): Boolean {
        if (!overlayManager.hasOverlayPermission()) return false
        overlayManager.markCurtainRequested(true)
        val intent = Intent(this, NightFilterService::class.java).setAction(NightFilterService.ACTION_ENGAGE_CURTAIN)
        return runCatching { ContextCompat.startForegroundService(this, intent) }.isSuccess
    }

    fun hideBlackScreen() = overlayManager.setSleepCurtainActive(active = false, showDimClock = false)

    suspend fun settingsChanged() = scheduleManager.syncRuntimeState(settingsRepository.settingsFlow.first())

    /** Picks a preset (TV settings, remote shortcut) and shows it right away, also while a schedule is waiting. */
    suspend fun applyPresetByHand(preset: NightPreset) {
        settingsRepository.applyPreset(preset)
        val turnOn = preset != NightPreset.DAYTIME_CLEAR
        val settings = settingsRepository.settingsFlow.first()
        if (settings.isAutomatic && evaluateNow(settings).effectiveEnabled != turnOn) {
            setFilterByHand(turnOn)
        } else {
            scheduleManager.syncRuntimeState(settings)
        }
    }

    /** Starts the sleep timer, turning the filter on first if an automatic mode is still waiting. */
    suspend fun startSleepTimer(minutes: Int) {
        settingsRepository.startSleepDrift(minutes, System.currentTimeMillis())
        val settings = settingsRepository.settingsFlow.first()
        if (minutes > 0 && !evaluateNow(settings).effectiveEnabled) {
            setFilterByHand(true)
        } else {
            scheduleManager.syncRuntimeState(settings)
        }
    }

    private companion object {
        const val PREVIEW_MILLIS = 8_000L
    }
}

enum class Preview { PICTURE, SOUND }

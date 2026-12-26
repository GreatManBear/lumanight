package com.lumanight.tv

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import com.lumanight.tv.audio.NightAudioController
import com.lumanight.tv.audio.SleepSoundGenerator
import com.lumanight.tv.audio.SoundDemo
import com.lumanight.tv.capabilities.OutsideLight
import com.lumanight.tv.capabilities.TvCapabilityDetector
import com.lumanight.tv.capabilities.isTvDevice
import com.lumanight.tv.data.SettingsRepository
import com.lumanight.tv.edition.DeepControls
import com.lumanight.tv.edition.Edition
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.AutoLevel
import com.lumanight.tv.model.SleepNoiseMode
import com.lumanight.tv.overlay.ScreenFilterOverlayManager
import com.lumanight.tv.remote.PhoneRemote
import com.lumanight.tv.scheduler.NightScheduleManager
import com.lumanight.tv.scheduler.ScheduleCalculator
import com.lumanight.tv.scheduler.ScheduleEvaluation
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
    val sleepSoundGenerator: SleepSoundGenerator by lazy { SleepSoundGenerator(this) }
    val outsideLight: OutsideLight by lazy { OutsideLight(this) }
    val soundDemo: SoundDemo by lazy { SoundDemo(this, audioController, appScope) }

    /** Only in the GitHub edition. */
    val deepControls: DeepControls? by lazy { Edition.deepControls(this) }
    val scheduleManager: NightScheduleManager by lazy { NightScheduleManager(this) }

    private var previewJob: Job? = null
    private val previewState = MutableStateFlow<Preview?>(null)

    /** What is being tried out for a few seconds although the night hasn't started. */
    val preview: StateFlow<Preview?> = previewState

    override fun onCreate() {
        super.onCreate()
        if (isTvDevice()) PhoneRemote.follow(this)
        // In case the app was ended before it could put the TV's own setting back.
        deepControls?.endTurnOff()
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
        if (turnOn) endOutside()
        val settings = settingsRepository.settingsFlow.first()
        if (!turnOn && settings.extraDimEnabled) settingsRepository.setExtraDim(false)
        if (settings.isAutomatic) {
            settingsRepository.setManualOverride(
                ScheduleCalculator.manualOverride(
                    turnOn = turnOn,
                    now = ZonedDateTime.now(),
                    settings = settings,
                    roomIsDark = capabilityDetector.isRoomDarkFlow.value,
                ),
                stopTimer = !turnOn,
            )
        } else {
            settingsRepository.setFilterEnabled(turnOn)
        }
        scheduleManager.syncRuntimeState(settingsRepository.settingsFlow.first())
    }

    /** Much darker right now, for a bright page in a dark room. Switches the filter on when it is off. */
    suspend fun setExtraDim(turnOn: Boolean) {
        if (turnOn) endOutside()
        val settings = settingsRepository.settingsFlow.first()
        val wasOn = evaluateNow(settings).effectiveEnabled
        if (turnOn) {
            if (!wasOn) setFilterByHand(true)
            settingsRepository.setExtraDim(true, turnedFilterOn = !wasOn)
        } else {
            settingsRepository.setExtraDim(false)
            // Not if the schedule has taken over in the meantime, or a sleep timer still needs the filter.
            val wouldBeOnAnyway = evaluateNow(settings.copy(filterEnabled = false, overrideUntilEpochMillis = 0L)).effectiveEnabled
            if (settings.extraDimTurnedFilterOn && !wouldBeOnAnyway && settings.driftStartEpochMillis == 0L) setFilterByHand(false)
        }
        settingsChanged()
    }

    /** Phones: full brightness without the filter for a while. Asking for the filter ends it early. */
    suspend fun setOutside(turnOn: Boolean) {
        val minutes = settingsRepository.settingsFlow.first().outsideMinutes
        settingsRepository.setOutsideUntil(if (turnOn) System.currentTimeMillis() + minutes * 60_000L else 0L)
        settingsChanged()
    }

    private suspend fun endOutside() {
        if (settingsRepository.settingsFlow.first().outsideUntilEpochMillis != 0L) settingsRepository.setOutsideUntil(0L)
    }

    /**
     * Automatic on or off with one tap, from the widget or its tile. "On" brings back the mode used last: hours or
     * sunset, or the dark room. "Off" keeps what is on screen now.
     */
    suspend fun setAutomatic(enabled: Boolean) {
        val settings = settingsRepository.settingsFlow.first()
        if (enabled) {
            if (settings.lastAutoWasDarkRoom) settingsRepository.setDarkRoomEnabled(true) else settingsRepository.setScheduleEnabled(true)
        } else {
            val showingNow = evaluateNow(settings).effectiveEnabled && overlayManager.hasOverlayPermission()
            settingsRepository.setScheduleEnabled(false)
            settingsRepository.setDarkRoomEnabled(false)
            settingsRepository.setFilterEnabled(showingNow)
        }
        settingsChanged()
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
        val (dim, warmth) = settings.levels
        overlayManager.showFilter(dim, warmth)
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
            if (evaluateNow(settings).effectiveEnabled || kind == Preview.PICTURE && !overlayManager.hasOverlayPermission()) {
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
            Preview.PICTURE -> overlayManager.hideFilter()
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
        settingsRepository.setLevels(dimPercent, warmthPercent)
        settingsChanged()
        previewPicture()
    }

    suspend fun chooseSleepSound(mode: SleepNoiseMode) {
        settingsRepository.setSleepNoiseMode(mode)
        settingsChanged()
        previewSound()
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

    /** Starts the sleep timer, turning the filter on first if it is off. */
    suspend fun startSleepTimer(minutes: Int) {
        if (minutes <= 0) return cancelSleepTimer()
        endOutside()
        val wasOn = evaluateNow(settingsRepository.settingsFlow.first()).effectiveEnabled
        settingsRepository.startSleepDrift(minutes, System.currentTimeMillis(), turnedFilterOn = !wasOn)
        val settings = settingsRepository.settingsFlow.first()
        if (!evaluateNow(settings).effectiveEnabled) {
            setFilterByHand(true)
        } else {
            scheduleManager.syncRuntimeState(settings)
        }
    }

    /** Stops the sleep timer and puts things back the way they were before it. */
    suspend fun cancelSleepTimer() {
        val settings = settingsRepository.settingsFlow.first()
        // Not if the schedule has taken over in the meantime: then the night simply goes on.
        val wouldBeOnAnyway = evaluateNow(settings.copy(filterEnabled = false, overrideUntilEpochMillis = 0L)).effectiveEnabled
        if (settings.timerTurnedFilterOn && !wouldBeOnAnyway) {
            setFilterByHand(false)
        } else {
            settingsRepository.cancelSleepDrift()
            settingsChanged()
        }
    }

    private companion object {
        const val PREVIEW_MILLIS = 8_000L
    }
}

enum class Preview { PICTURE, SOUND }

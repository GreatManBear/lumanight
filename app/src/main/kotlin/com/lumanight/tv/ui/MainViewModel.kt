package com.lumanight.tv.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lumanight.tv.LumaNightApplication
import com.lumanight.tv.Preview
import com.lumanight.tv.audio.AudioDiagnostics
import com.lumanight.tv.capabilities.TvCapabilities
import com.lumanight.tv.capabilities.isTvDevice
import com.lumanight.tv.data.SettingsRepository
import com.lumanight.tv.engine.AutoSleepResolver
import com.lumanight.tv.engine.CapabilityFlags
import com.lumanight.tv.engine.ResolvedAudioConfig
import com.lumanight.tv.engine.ResolvedNightState
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.AutoLevel
import com.lumanight.tv.model.ColorSpectrumMode
import com.lumanight.tv.model.CompressionStrength
import com.lumanight.tv.model.DisplayPanelProfile
import com.lumanight.tv.model.DisplayPanelSelection
import com.lumanight.tv.model.DriftEndAction
import com.lumanight.tv.model.DspAttachMode
import com.lumanight.tv.model.NightPlan
import com.lumanight.tv.model.NightPreset
import com.lumanight.tv.model.SavedLook
import com.lumanight.tv.model.SavedLooks
import com.lumanight.tv.model.ScheduleRepeat
import com.lumanight.tv.model.SleepNoiseMode
import com.lumanight.tv.model.SoundProfilePreset
import com.lumanight.tv.remote.PhoneRemote
import com.lumanight.tv.scheduler.LatitudeZone
import com.lumanight.tv.scheduler.ScheduleBoundaries
import com.lumanight.tv.scheduler.ScheduleCalculator
import com.lumanight.tv.scheduler.ScheduleEvaluation
import com.lumanight.tv.scheduler.SchedulePhase
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.ZonedDateTime

data class MainUiState(
    val settings: AppSettings = AppSettings(),
    val now: ZonedDateTime = ZonedDateTime.now(),
    val capabilities: TvCapabilities = TvCapabilities(),
    val scheduleEvaluation: ScheduleEvaluation = ScheduleEvaluation(
        phase = SchedulePhase.DAY,
        effectiveEnabled = false,
        fullDimPercent = 0,
        fullWarmthPercent = 0,
    ),
    val effectiveBoundaries: ScheduleBoundaries = ScheduleBoundaries(
        dayStartMinutes = AppSettings.DEFAULT_DAY_START_MINUTES,
        eveningStartMinutes = AppSettings.DEFAULT_EVENING_START_MINUTES,
        nightStartMinutes = AppSettings.DEFAULT_NIGHT_START_MINUTES,
    ),
    val isCurtainActive: Boolean = false,
    val resolvedState: ResolvedNightState = ResolvedNightState(
        isFilterActive = false,
        dimPercent = NightPreset.LATE_NIGHT.dimPercent,
        warmthPercent = NightPreset.LATE_NIGHT.warmthPercent,
        spectrumMode = ColorSpectrumMode.WARM_AMBER,
        antiFlashPercent = AppSettings.DEFAULT_ANTI_FLASH_PERCENT,
        edgeVignettePercent = AppSettings.DEFAULT_EDGE_VIGNETTE_PERCENT,
        extraDimBoostPercent = 0,
        systemBrightnessSyncEnabled = false,
        systemBrightnessPercent = AppSettings.DEFAULT_SYSTEM_BRIGHTNESS_PERCENT,
        driftProgress = null,
        driftRemainingMinutes = null,
        targetVolumeCapPercent = null,
        shouldTriggerMediaPause = false,
        shouldEngageSleepCurtain = false,
        noiseBedMode = SleepNoiseMode.OFF,
        noiseBedLevelPercent = AppSettings.DEFAULT_SLEEP_NOISE_LEVEL_PERCENT,
        audioConfig = ResolvedAudioConfig(
            dspEnabled = false,
            attachMode = DspAttachMode.AUTO,
            subBassCutDb = -10,
            lowMidDb = -2,
            dialogueClarityDb = 4,
            trebleSoftenDb = -5,
            compression = CompressionStrength.HEAVY_SLEEP,
            limiterCeilingDb = -6,
            makeupGainDb = 4,
            narrowSoundstage = true,
        ),
        effectivePanelProfile = DisplayPanelProfile.BALANCED_LCD,
        panelOptimizationActive = true,
        blackFloorLiftScale = 1f,
        warmthTintFloorScale = 1f,
        cornerGlowMaskActive = false,
        verticalViewingCompPercent = 0,
        fastOledBurnInOrbit = false,
    ),
    val audioDiagnostics: AudioDiagnostics = AudioDiagnostics(
        currentVolume = 0,
        minVolume = 0,
        maxVolume = 100,
        isVolumeFixed = false,
        dynamicsProcessingSupported = false,
        activeEffectSessionsCount = 0,
        usingGlobalMixSession = false,
        activeEngineLabel = "Scanning...",
        lastEffectError = null,
    ),
    val showDisclosureDialog: Boolean = false,
    val showPermissionHelpDialog: Boolean = false,
    val statusBannerMessage: String? = null,
    val preview: Preview? = null,
    val phoneRemoteAvailable: Boolean = false,
    val phoneRemoteAddress: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as LumaNightApplication
    private val settingsRepository = app.settingsRepository
    private val capabilityDetector = app.capabilityDetector
    private val overlayManager = app.overlayManager
    private val audioController = app.audioController
    private val scheduleManager = app.scheduleManager

    private val isTv = application.isTvDevice()
    private val phoneRemoteAvailable = isTv && PhoneRemote.isAvailable(application)

    private val audioDiagnosticsState = MutableStateFlow(audioController.getAudioDiagnostics())
    private val showDisclosureState = MutableStateFlow(false)
    private val showHelpDialogState = MutableStateFlow(false)
    private val statusMessageState = MutableStateFlow<String?>(null)

    private val clockTicker = flow {
        while (true) {
            emit(ZonedDateTime.now())
            delay(15_000L)
        }
    }

    private data class UiOverlaySnapshot(
        val audioDiagnostics: AudioDiagnostics,
        val isCurtainActive: Boolean,
        val showDisclosure: Boolean,
        val showHelp: Boolean,
        val statusMessage: String?,
        val preview: Preview?,
        val phoneRemoteAddress: String?,
    )

    private val uiOverlayFlow = combine(
        audioDiagnosticsState,
        audioController.activeSessionCount,
        overlayManager.isCurtainActiveFlow,
        showDisclosureState,
        showHelpDialogState,
        statusMessageState,
        app.preview,
        PhoneRemote.address,
    ) { values ->
        val baseAudio = values[0] as AudioDiagnostics
        val activeSessions = values[1] as Int
        val curtainActive = values[2] as Boolean
        val showDisclosure = values[3] as Boolean
        val showHelp = values[4] as Boolean
        val statusMessage = values[5] as String?
        UiOverlaySnapshot(
            audioDiagnostics = baseAudio.copy(activeEffectSessionsCount = activeSessions),
            isCurtainActive = curtainActive,
            showDisclosure = showDisclosure,
            showHelp = showHelp,
            statusMessage = statusMessage,
            preview = values[6] as Preview?,
            phoneRemoteAddress = values[7] as String?,
        )
    }

    val uiState: StateFlow<MainUiState> = combine(
        settingsRepository.settingsFlow,
        capabilityDetector.capabilitiesFlow,
        clockTicker,
        uiOverlayFlow,
        capabilityDetector.isRoomDarkFlow,
    ) { settings, capabilities, now, snapshot, roomIsDark ->
        val boundaries = ScheduleCalculator.resolveBoundaries(settings)
        val evaluation = ScheduleCalculator.evaluateSchedule(
            now = now,
            settings = settings,
            roomIsDark = roomIsDark,
        )
        val resolved = AutoSleepResolver.resolveEffectiveState(
            settings = settings,
            scheduleEvaluation = evaluation,
            capabilities = CapabilityFlags(
                isHdrCurrentlyActive = capabilities.isHdrCurrentlyActive,
                ambientLux = capabilities.currentAmbientLux,
                isVolumeFixed = capabilities.isVolumeFixed,
                supportsGlobalSession0Dsp = capabilities.supportsGlobalSession0Dsp,
                detectedPanelProfile = capabilities.panelDetection.detectedProfile,
            ),
            nowEpochMillis = now.toInstant().toEpochMilli(),
        )
        MainUiState(
            settings = settings,
            capabilities = capabilities,
            now = now,
            scheduleEvaluation = evaluation,
            effectiveBoundaries = boundaries,
            isCurtainActive = snapshot.isCurtainActive,
            resolvedState = resolved,
            audioDiagnostics = snapshot.audioDiagnostics,
            showDisclosureDialog = snapshot.showDisclosure,
            showPermissionHelpDialog = snapshot.showHelp,
            statusBannerMessage = snapshot.statusMessage,
            preview = snapshot.preview,
            phoneRemoteAvailable = phoneRemoteAvailable,
            phoneRemoteAddress = snapshot.phoneRemoteAddress,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState(
            capabilities = capabilityDetector.capabilitiesFlow.value,
            audioDiagnostics = audioController.getAudioDiagnostics(),
        ),
    )

    fun refreshDiagnosticsAndSync(forceReprobeDsp: Boolean = false) {
        capabilityDetector.refreshCapabilities(forceReprobeDsp = forceReprobeDsp)
        audioDiagnosticsState.value = audioController.getAudioDiagnostics()
        viewModelScope.launch {
            val current = settingsRepository.settingsFlow.first()
            scheduleManager.syncRuntimeState(current)
        }
    }

    // --- Auto Sleep Mode & Sleep Curtain Actions ---

    fun toggleMasterFilter() {
        viewModelScope.launch {
            val current = settingsRepository.settingsFlow.first()
            // Judge by what is on screen: with a schedule armed, filterEnabled alone is not the real state.
            val targetEnabled = !app.evaluateNow(current).effectiveEnabled ||
                !overlayManager.hasOverlayPermission()
            if (targetEnabled && !overlayManager.hasOverlayPermission()) {
                settingsRepository.setFilterEnabled(true)
                requestOverlayPermissionFlow()
                return@launch
            }
            app.setFilterByHand(targetEnabled)
            if (current.scheduleEnabled) {
                statusMessageState.value = if (targetEnabled) {
                    "On now. Your nightly schedule stays set."
                } else {
                    "Off for now. Your nightly schedule stays set."
                }
            }
            syncCurrentSettings()
        }
    }

    fun setPhoneAutoMode(mode: AutoMode) {
        viewModelScope.launch {
            val current = settingsRepository.settingsFlow.first()
            val showingNow = app.evaluateNow(current).effectiveEnabled && overlayManager.hasOverlayPermission()
            when (mode) {
                AutoMode.OFF -> {
                    settingsRepository.setScheduleEnabled(false)
                    settingsRepository.setDarkRoomEnabled(false)
                    // Keep whatever is on screen now instead of reviving an old manual on/off state.
                    settingsRepository.setFilterEnabled(showingNow)
                }
                AutoMode.DARK_ROOM -> settingsRepository.setDarkRoomEnabled(true)
                AutoMode.HOURS, AutoMode.SUNSET -> {
                    settingsRepository.setUseSolarSchedule(mode == AutoMode.SUNSET)
                    settingsRepository.setScheduleEnabled(true)
                }
            }
            if (mode != AutoMode.OFF && !overlayManager.hasOverlayPermission()) {
                requestOverlayPermissionFlow()
                return@launch
            }
            syncCurrentSettings()
        }
    }

    fun extendSleepTimer() {
        viewModelScope.launch {
            settingsRepository.extendSleepDrift(AppSettings.DRIFT_EXTEND_MINUTES)
            syncCurrentSettings()
        }
    }

    fun setAutoNightSoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAutoNightSoundEnabled(enabled)
            syncCurrentSettings()
        }
    }

    fun setAutoVolumeDriftEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAutoVolumeDriftEnabled(enabled)
            syncCurrentSettings()
        }
    }

    // --- Sleep Drift Timer & Daily / Solar Schedule Actions ---

    fun startSleepDrift(durationMinutes: Int) {
        viewModelScope.launch {
            if (durationMinutes > 0 && !overlayManager.hasOverlayPermission()) {
                // Don't start counting before the filter can show.
                requestOverlayPermissionFlow()
                return@launch
            }
            app.startSleepTimer(durationMinutes)
            syncCurrentSettings()
            statusMessageState.value = if (durationMinutes > 0) {
                "Sleep timer started for $durationMinutes minutes."
            } else {
                "Sleep timer turned off."
            }
        }
    }

    fun cancelSleepDrift() {
        viewModelScope.launch {
            settingsRepository.cancelSleepDrift()
            syncCurrentSettings()
            statusMessageState.value = "Sleep timer turned off."
        }
    }

    fun setDriftEndAction(action: DriftEndAction) {
        viewModelScope.launch {
            settingsRepository.setDriftEndAction(action)
            syncCurrentSettings()
        }
    }

    fun setDarkClockOnCurtain(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setDarkClockOnCurtain(enabled)
            syncCurrentSettings()
        }
    }

    fun setUseSolarSchedule(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setUseSolarSchedule(enabled)
            syncCurrentSettings()
        }
    }

    fun setLatitudeZone(zone: LatitudeZone) {
        viewModelScope.launch {
            settingsRepository.setLatitudeZone(zone)
            syncCurrentSettings()
        }
    }

    fun setSolarSunsetOffsetMinutes(offset: Int) {
        viewModelScope.launch {
            settingsRepository.setSolarSunsetOffsetMinutes(offset)
            syncCurrentSettings()
        }
    }

    fun setEveningStageEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setEveningStageEnabled(enabled)
            syncCurrentSettings()
        }
    }

    fun adjustEveningStartMinutes(delta: Int) {
        viewModelScope.launch {
            val current = settingsRepository.settingsFlow.first()
            settingsRepository.setEveningStartMinutes(current.eveningStartMinutes + delta)
            syncCurrentSettings()
        }
    }

    fun adjustNightStartMinutes(delta: Int) {
        viewModelScope.launch {
            val current = settingsRepository.settingsFlow.first()
            settingsRepository.setNightStartMinutes(current.nightStartMinutes + delta)
            syncCurrentSettings()
        }
    }

    fun adjustDayStartMinutes(delta: Int) {
        viewModelScope.launch {
            val current = settingsRepository.settingsFlow.first()
            settingsRepository.setDayStartMinutes(current.dayStartMinutes + delta)
            syncCurrentSettings()
        }
    }

    fun selectFadeDuration(minutes: Int) {
        viewModelScope.launch {
            settingsRepository.setFadeDurationMinutes(minutes)
            syncCurrentSettings()
        }
    }

    fun setScheduleRepeat(repeat: ScheduleRepeat) = change { setScheduleRepeat(repeat) }

    fun setWeekendHours(startMinutes: Int, endMinutes: Int) = change { setWeekendHours(startMinutes, endMinutes) }

    fun setPickedNight(day: DayOfWeek, plan: NightPlan) = change { setPickedNight(day, plan) }

    fun setWakeFadeMinutes(minutes: Int) = change { setWakeFadeMinutes(minutes) }

    fun setAdvancedMode(enabled: Boolean) = change { setAdvancedMode(enabled) }

    fun saveLook(name: String) = change {
        val settings = settingsFlow.first()
        val levels = AutoSleepResolver.steadyLevels(settings)
        val cleanName = SavedLooks.cleanName(name).ifEmpty { SavedLooks.nextName(settings.savedLooks) }
        saveLook(SavedLook(cleanName, levels.dimPercent, levels.warmthPercent, levels.spectrum.id))
        statusMessageState.value = "Saved as $cleanName."
    }

    fun removeLook(name: String) = change { removeLook(name) }

    private fun change(edit: suspend SettingsRepository.() -> Unit) {
        viewModelScope.launch {
            settingsRepository.edit()
            syncCurrentSettings()
        }
    }

    // --- Picture ---

    /** The TV's big switch: every night by itself, or not at all. */
    fun setAutoNight(enabled: Boolean) {
        viewModelScope.launch {
            app.setAutoNight(enabled)
            if (enabled && !overlayManager.hasOverlayPermission()) requestOverlayPermissionFlow() else syncCurrentSettings()
        }
    }

    fun selectAutoLevel(level: AutoLevel) = shown { app.chooseAutoLevel(level) }

    fun showPreview() = shown { app.previewPicture() }

    fun applyLook(dimPercent: Int, warmthPercent: Int, spectrum: ColorSpectrumMode) = shown {
        settingsRepository.applyLook(dimPercent, warmthPercent, spectrum, turnOn = !isTv)
        if (isTv) app.previewPicture()
    }

    /** Phone: Auto 1, 2 or 3 as the level for the nights, without switching the filter on now. */
    fun setAutomaticLevel(level: AutoLevel) = change {
        applyLook(level.dimPercent, level.warmthPercent, ColorSpectrumMode.WARM_AMBER, turnOn = false)
    }

    fun setDimPercent(percent: Int) = shown {
        if (isTv) app.chooseNightLevels(dimPercent = percent) else settingsRepository.setDimPercent(percent)
    }

    fun setWarmthPercent(percent: Int) = shown {
        if (isTv) app.chooseNightLevels(warmthPercent = percent) else settingsRepository.setWarmthPercent(percent)
    }

    fun setColorSpectrumMode(mode: ColorSpectrumMode) = fineTune { setColorSpectrumMode(mode) }

    fun setAntiFlashSoftenerPercent(percent: Int) = fineTune { setAntiFlashSoftenerPercent(percent) }

    fun setEdgeVignettePercent(percent: Int) = fineTune { setEdgeVignettePercent(percent) }

    private fun fineTune(edit: suspend SettingsRepository.() -> Unit) = shown {
        app.leaveAutoLevel()
        settingsRepository.edit()
        app.previewPicture()
    }

    /** For changes that need the overlay permission to be seen. */
    private fun shown(change: suspend () -> Unit) {
        viewModelScope.launch {
            change()
            if (overlayManager.hasOverlayPermission()) syncCurrentSettings() else requestOverlayPermissionFlow()
        }
    }

    fun engageSleepCurtain() {
        if (!app.showBlackScreen()) requestOverlayPermissionFlow()
    }

    // --- Phone remote ---

    fun setPhoneRemote(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setPhoneRemote(enabled, PhoneRemote.newCode()) }
    }


    fun setDisplayPanelSelection(selection: DisplayPanelSelection) {
        viewModelScope.launch {
            settingsRepository.setDisplayPanelSelection(selection)
            syncCurrentSettings()
        }
    }

    fun toggleSystemBrightnessSync(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            // Save the choice first so it takes effect as soon as the permission is granted.
            settingsRepository.setSystemBrightnessSyncEnabled(enabled)
            if (enabled && !Settings.System.canWrite(context)) {
                requestWriteSettingsPermission(context)
                return@launch
            }
            syncCurrentSettings()
        }
    }

    fun setSystemBrightnessPercent(percent: Int) {
        viewModelScope.launch {
            settingsRepository.setSystemBrightnessPercent(percent)
            syncCurrentSettings()
        }
    }

    // --- Sound ---

    fun setSleepNoiseMode(mode: SleepNoiseMode) {
        viewModelScope.launch {
            app.chooseSleepSound(mode)
            syncCurrentSettings()
        }
    }

    fun setSleepNoiseLevelPercent(percent: Int) {
        viewModelScope.launch {
            settingsRepository.setSleepNoiseLevelPercent(percent)
            syncCurrentSettings()
            if (isTv) app.previewSound()
        }
    }

    fun selectSoundProfilePreset(preset: SoundProfilePreset) {
        viewModelScope.launch {
            settingsRepository.applySoundProfilePreset(preset)
            syncCurrentSettings()
        }
    }

    fun setSubBassCutDb(db: Int) {
        viewModelScope.launch {
            settingsRepository.setSubBassCutDb(db)
            syncCurrentSettings()
        }
    }

    fun setDialogueClarityDb(db: Int) {
        viewModelScope.launch {
            settingsRepository.setDialogueClarityDb(db)
            syncCurrentSettings()
        }
    }

    fun setNightVolumePercent(percent: Int) {
        viewModelScope.launch {
            settingsRepository.setNightVolumePercent(percent)
            syncCurrentSettings()
        }
    }

    fun setSleepWhisperVolumePercent(percent: Int) {
        viewModelScope.launch {
            settingsRepository.setSleepWhisperVolumePercent(percent)
            syncCurrentSettings()
        }
    }

    fun testNightVolumeStepDownNow() {
        viewModelScope.launch {
            val current = settingsRepository.settingsFlow.first()
            val diagnostics = audioController.getAudioDiagnostics()
            audioDiagnosticsState.value = diagnostics

            if (diagnostics.isVolumeFixed) {
                statusMessageState.value =
                    "Your sound system controls the volume, so LumaNight can't change it."
                return@launch
            }
            val targetPercent = current.nightVolumePercent
            val changed = audioController.applyNightVolumeStepDown(targetPercent)
            audioDiagnosticsState.value = audioController.getAudioDiagnostics()
            statusMessageState.value = if (changed) {
                "The volume is now $targetPercent%, as it will be at night."
            } else {
                "The volume is already at $targetPercent% or lower, so nothing changes."
            }
        }
    }

    // --- Permissions & Native TV Settings Shortcuts ---

    fun requestOverlayPermissionFlow() {
        showDisclosureState.value = true
    }

    fun dismissDisclosure() {
        showDisclosureState.value = false
    }

    fun acceptDisclosureAndLaunchSettings(context: Context) {
        showDisclosureState.value = false
        viewModelScope.launch {
            settingsRepository.setOverlayDisclosureAccepted(true)
        }
        val launched = launchOverlaySettingsWithFallback(context)
        if (!launched) {
            showHelpDialogState.value = true
        }
    }

    fun requestWriteSettingsPermission(context: Context) {
        val packageUri = "package:${context.packageName}".toUri()
        val candidates = listOf(
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, packageUri),
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri),
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) {
                return
            }
        }
        statusMessageState.value =
            "This device hides the \"Modify system settings\" permission. The filter still works without it."
    }

    fun openScreensaverSettings(context: Context) {
        openSettingsFallback(
            context = context,
            actions = listOf(Settings.ACTION_DREAM_SETTINGS, Settings.ACTION_DISPLAY_SETTINGS, Settings.ACTION_SETTINGS),
            fallbackHint = "Open TV Settings -> System -> Ambient Mode / Screensaver -> LumaNight Dark Clock.",
        )
    }

    fun openAppBatteryInfo(context: Context) {
        val packageUri = "package:${context.packageName}".toUri()
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isFailure) {
            openGeneralTvSettings(context)
        }
    }

    fun openNativeDisplaySettings(context: Context) {
        openSettingsFallback(
            context = context,
            actions = listOf(Settings.ACTION_DISPLAY_SETTINGS, Settings.ACTION_SETTINGS),
            fallbackHint = "Open TV Settings -> Display & Sound -> Picture.",
        )
    }

    fun openNativeSoundSettings(context: Context) {
        openSettingsFallback(
            context = context,
            actions = listOf(Settings.ACTION_SOUND_SETTINGS, Settings.ACTION_SETTINGS),
            fallbackHint = "Open TV Settings -> Display & Sound -> Sound.",
        )
    }

    fun openPermissionHelpDialog() {
        showHelpDialogState.value = true
    }

    fun dismissPermissionHelpDialog() {
        showHelpDialogState.value = false
    }

    fun openGeneralTvSettings(context: Context) {
        showHelpDialogState.value = false
        openSettingsFallback(
            context = context,
            actions = listOf(Settings.ACTION_SETTINGS),
            fallbackHint = "Open Android TV Settings -> Apps -> Special app access -> Display over other apps.",
        )
    }

    fun clearStatusBanner() {
        statusMessageState.value = null
    }

    private suspend fun syncCurrentSettings() {
        val updated = settingsRepository.settingsFlow.first()
        scheduleManager.syncRuntimeState(updated)
        capabilityDetector.refreshCapabilities(forceReprobeDsp = false)
        audioDiagnosticsState.value = audioController.getAudioDiagnostics()
    }

    private fun launchOverlaySettingsWithFallback(context: Context): Boolean {
        val packageUri = "package:${context.packageName}".toUri()
        val candidateIntents = listOf(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri),
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri),
        )

        for (intent in candidateIntents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val started = runCatching { context.startActivity(intent) }.isSuccess
            if (started) return true
        }
        return false
    }

    private fun openSettingsFallback(
        context: Context,
        actions: List<String>,
        fallbackHint: String,
    ) {
        for (action in actions) {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) {
                return
            }
        }
        statusMessageState.value = fallbackHint
    }
}

package com.lumanight.tv.capabilities

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Display
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.function.Consumer

/**
 * Runtime hardware, display, sensor, permission, and audio DSP capability detector.
 * Probes capabilities safely so LumaNight TV adapts automatically to any Android TV / Google TV.
 */
class TvCapabilityDetector(private val context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val displayManager = appContext.getSystemService(DisplayManager::class.java)
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val sensorManager = appContext.getSystemService(SensorManager::class.java)
    private val powerManager = appContext.getSystemService(PowerManager::class.java)

    private data class DspProbeResult(
        val supportsDynamicsProcessing: Boolean,
        val supportsHardwareEqualizer: Boolean,
        val hardwareEqualizerBands: Int,
        val supportsLoudnessEnhancer: Boolean,
        val supportsBassBoost: Boolean,
        val supportsVirtualizer: Boolean,
        val supportsGlobalSession0Dsp: Boolean,
    )

    private val isTv = appContext.isTvDevice()

    @Volatile
    private var cachedDspProbe: DspProbeResult? = null

    @Volatile
    private var latestAmbientLux: Float? = null

    @Volatile
    private var monitoringEnabled = false

    private val _capabilitiesFlow = MutableStateFlow(TvCapabilities())
    val capabilitiesFlow: StateFlow<TvCapabilities> = _capabilitiesFlow.asStateFlow()

    private val lightSensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.values.isNotEmpty()) {
                latestAmbientLux = event.values[0]
                refreshCapabilities(forceReprobeDsp = false)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val _isRoomDarkFlow = MutableStateFlow(false)

    /** Only updated while [setDarkRoomMonitoring] is on. */
    val isRoomDarkFlow: StateFlow<Boolean> = _isRoomDarkFlow.asStateFlow()

    private var darkRoomMonitoring = false
    private var pendingRoomDark: Boolean? = null
    private val confirmRoomChange = Runnable {
        val dark = pendingRoomDark ?: return@Runnable
        pendingRoomDark = null
        // With the screen off the phone is usually in a pocket or face down, which says nothing about the room.
        if (!dark || powerManager?.isInteractive != false) _isRoomDarkFlow.value = dark
    }

    private val darkRoomListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val lux = event.values.firstOrNull() ?: return
            val dark = RoomLight.isDark(lux, currentlyDark = _isRoomDarkFlow.value)
            if (dark == _isRoomDarkFlow.value) {
                pendingRoomDark = null
                mainHandler.removeCallbacks(confirmRoomChange)
            } else if (pendingRoomDark != dark) {
                // Wait a moment so a passing shadow or a lamp flicker doesn't switch the filter.
                pendingRoomDark = dark
                mainHandler.removeCallbacks(confirmRoomChange)
                mainHandler.postDelayed(confirmRoomChange, if (dark) RoomLight.DARK_DELAY_MS else RoomLight.BRIGHT_DELAY_MS)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun setDarkRoomMonitoring(enabled: Boolean) {
        if (darkRoomMonitoring == enabled) return
        val lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)
        if (enabled && lightSensor != null) {
            darkRoomMonitoring =
                sensorManager.registerListener(darkRoomListener, lightSensor, SensorManager.SENSOR_DELAY_NORMAL, mainHandler)
        } else {
            darkRoomMonitoring = false
            sensorManager?.unregisterListener(darkRoomListener)
            mainHandler.removeCallbacks(confirmRoomChange)
            pendingRoomDark = null
            _isRoomDarkFlow.value = false
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshCapabilities(forceReprobeDsp = false)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshCapabilities(forceReprobeDsp = false)
        }
    }

    private val hdrSdrListener: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        Consumer<Display> {
            refreshCapabilities(forceReprobeDsp = false)
        }
    } else {
        null
    }

    init {
        refreshCapabilities(forceReprobeDsp = true)
    }

    fun refreshCapabilities(forceReprobeDsp: Boolean = false): TvCapabilities {
        val dsp = if (forceReprobeDsp || cachedDspProbe == null) {
            probeAudioDspCapabilities().also { cachedDspProbe = it }
        } else {
            cachedDspProbe!!
        }

        val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        val lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)

        val hasOverlayPermission = Settings.canDrawOverlays(appContext)
        val hasWriteSettingsPermission = Settings.System.canWrite(appContext)
        val hasSystemBrightnessKey = runCatching {
            Settings.System.getInt(appContext.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
            true
        }.getOrDefault(false)

        @Suppress("DEPRECATION")
        val hdrTypes = display?.hdrCapabilities?.supportedHdrTypes
            ?.toList()
            ?.mapNotNull { type ->
                when (type) {
                    Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> "Dolby Vision"
                    Display.HdrCapabilities.HDR_TYPE_HDR10 -> "HDR10"
                    Display.HdrCapabilities.HDR_TYPE_HLG -> "HLG"
                    4 -> "HDR10+" // HDR_TYPE_HDR10_PLUS (API 29+)
                    else -> null
                }
            }
            ?.distinct()
            ?: emptyList()

        var supportsLiveHdrRatio = false
        var currentHdrRatio = 1.0f
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && display != null) {
            supportsLiveHdrRatio = display.isHdrSdrRatioAvailable
            if (supportsLiveHdrRatio) {
                currentHdrRatio = runCatching { display.hdrSdrRatio }.getOrDefault(1.0f)
            }
        }

        val resolutionAndHz = if (display != null) {
            val mode = display.mode
            val supportedHz = display.supportedModes
                .map { it.refreshRate.toInt() }
                .distinct()
                .sorted()
            "${mode.physicalWidth}x${mode.physicalHeight} @ ${mode.refreshRate.toInt()}Hz (Modes: ${
                supportedHz.joinToString("/")
            }Hz)"
        } else {
            "Unknown"
        }

        val supportsWideColorGamut = display?.isWideColorGamut == true
        val supportsMinimalPostProcessing = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display?.isMinimalPostProcessingSupported == true
        } else {
            false
        }

        val isVolumeFixed = audioManager?.isVolumeFixed == true
        val minVol = audioManager?.getStreamMinVolume(AudioManager.STREAM_MUSIC) ?: 0
        val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 100
        val outputDevices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) ?: emptyArray()
        val outputNames = outputDevices.mapNotNull { mapAudioDeviceType(it) }.distinct()
        val isHeadphoneOrBt = outputDevices.any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }

        var supportsSpatializer = false
        var spatializerEnabled = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2 && audioManager != null) {
            runCatching {
                val spatializer = audioManager.spatializer
                supportsSpatializer = spatializer.isAvailable
                spatializerEnabled = spatializer.isEnabled
            }
        }

        val isIgnoringBattery = powerManager?.isIgnoringBatteryOptimizations(appContext.packageName) == true
        val brandGuidance = TvBrandAdvisor.detectCurrentDevice()
        val panelDetection = DisplayPanelDetector.detectFromDisplay(display, brandGuidance)

        val snapshot = TvCapabilities(
            hasOverlayPermission = hasOverlayPermission,
            supportsWriteSystemSettings = true,
            hasWriteSettingsPermission = hasWriteSettingsPermission,
            hasSystemBrightnessKey = hasSystemBrightnessKey,
            isIgnoringBatteryOptimizations = isIgnoringBattery,
            brandGuidance = brandGuidance,
            supportedHdrFormats = hdrTypes,
            supportsLiveHdrSdrRatio = supportsLiveHdrRatio,
            currentHdrSdrRatio = currentHdrRatio,
            hasAmbientLightSensor = lightSensor != null,
            ambientSensorName = lightSensor?.name,
            currentAmbientLux = latestAmbientLux,
            displayResolutionAndHz = resolutionAndHz,
            supportsWideColorGamut = supportsWideColorGamut,
            supportsMinimalPostProcessing = supportsMinimalPostProcessing,
            isVolumeFixed = isVolumeFixed,
            volumeStepsRange = minVol..maxVol,
            activeAudioOutputs = outputNames,
            isHeadphoneOrBluetoothOutput = isHeadphoneOrBt,
            supportsDynamicsProcessing = dsp.supportsDynamicsProcessing,
            supportsHardwareEqualizer = dsp.supportsHardwareEqualizer,
            hardwareEqualizerBands = dsp.hardwareEqualizerBands,
            supportsLoudnessEnhancer = dsp.supportsLoudnessEnhancer,
            supportsBassBoost = dsp.supportsBassBoost,
            supportsVirtualizer = dsp.supportsVirtualizer,
            supportsGlobalSession0Dsp = dsp.supportsGlobalSession0Dsp,
            supportsSpatializer = supportsSpatializer,
            isSpatializerEnabled = spatializerEnabled,
            panelDetection = panelDetection,
        )

        _capabilitiesFlow.value = snapshot
        return snapshot
    }

    fun setSensorMonitoringEnabled(enabled: Boolean) {
        if (monitoringEnabled == enabled) return
        monitoringEnabled = enabled

        val lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)
        val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)

        if (enabled) {
            // Phones never use live light/HDR input, so skip it to save battery.
            if (isTv && lightSensor != null) {
                sensorManager.registerListener(
                    lightSensorListener,
                    lightSensor,
                    SensorManager.SENSOR_DELAY_NORMAL,
                    mainHandler,
                )
            }
            audioManager?.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && display != null) {
                @Suppress("UNCHECKED_CAST")
                val consumer = hdrSdrListener as? Consumer<Display>
                if (isTv && consumer != null && display.isHdrSdrRatioAvailable) {
                    runCatching {
                        display.registerHdrSdrRatioChangedListener(
                            appContext.mainExecutor,
                            consumer,
                        )
                    }
                }
            }
        } else {
            runCatching { sensorManager?.unregisterListener(lightSensorListener) }
            runCatching { audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && display != null) {
                @Suppress("UNCHECKED_CAST")
                val consumer = hdrSdrListener as? Consumer<Display>
                if (consumer != null) {
                    runCatching { display.unregisterHdrSdrRatioChangedListener(consumer) }
                }
            }
        }
    }

    private fun probeAudioDspCapabilities(): DspProbeResult {
        val descriptors = runCatching { AudioEffect.queryEffects().toList() }.getOrDefault(emptyList())
        val supportsDp = descriptors.any { it.type == AudioEffect.EFFECT_TYPE_DYNAMICS_PROCESSING }
        val supportsEq = descriptors.any { it.type == AudioEffect.EFFECT_TYPE_EQUALIZER }
        val supportsLoudness = descriptors.any { it.type == AudioEffect.EFFECT_TYPE_LOUDNESS_ENHANCER }
        val supportsBass = descriptors.any { it.type == AudioEffect.EFFECT_TYPE_BASS_BOOST }
        val supportsVirt = descriptors.any { it.type == AudioEffect.EFFECT_TYPE_VIRTUALIZER }

        var eqBands = 0
        if (supportsEq && audioManager != null) {
            runCatching {
                val tempSession = audioManager.generateAudioSessionId()
                if (tempSession > 0) {
                    val eq = Equalizer(0, tempSession)
                    eqBands = eq.numberOfBands.toInt()
                    eq.release()
                }
            }
        }

        // Safely probe once whether firmware permits attaching DSP to global session 0
        var session0Supported = false
        if (supportsDp) {
            session0Supported = runCatching {
                val config = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    false,
                    0,
                    false,
                    0,
                    false,
                    0,
                    false,
                ).build()
                val dp = DynamicsProcessing(0, 0, config)
                dp.release()
                true
            }.getOrDefault(false)
        } else if (supportsEq) {
            session0Supported = runCatching {
                val eq = Equalizer(0, 0)
                if (eqBands == 0) {
                    eqBands = eq.numberOfBands.toInt()
                }
                eq.release()
                true
            }.getOrDefault(false)
        }

        return DspProbeResult(
            supportsDynamicsProcessing = supportsDp,
            supportsHardwareEqualizer = supportsEq,
            hardwareEqualizerBands = eqBands,
            supportsLoudnessEnhancer = supportsLoudness,
            supportsBassBoost = supportsBass,
            supportsVirtualizer = supportsVirt,
            supportsGlobalSession0Dsp = session0Supported,
        )
    }

    private fun mapAudioDeviceType(device: AudioDeviceInfo): String? = when (device.type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "TV Speakers"
        AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI ARC"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth Audio"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headphones"
        AudioDeviceInfo.TYPE_LINE_DIGITAL -> "Optical / S/PDIF"
        AudioDeviceInfo.TYPE_LINE_ANALOG -> "Analog Line Out"
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Audio"
        else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            device.type == AudioDeviceInfo.TYPE_HDMI_EARC
        ) {
            "HDMI eARC"
        } else {
            null
        }
    }
}

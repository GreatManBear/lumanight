package com.lumanight.tv.capabilities

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioDeviceCallback
import android.media.AudioTrack
import android.media.AudioFormat
import android.media.AudioAttributes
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Runtime hardware, display, sensor, permission, and audio DSP capability detector.
 * Probes capabilities safely so LumaNight TV adapts automatically to any Android TV / Google TV.
 */
class TvCapabilityDetector(private val context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val sensorManager = appContext.getSystemService(SensorManager::class.java)
    private val powerManager = appContext.getSystemService(PowerManager::class.java)

    private data class DspProbeResult(
        val supportsDynamicsProcessing: Boolean,
        val supportsHardwareEqualizer: Boolean,
        val hardwareEqualizerBands: Int,
        val supportsLoudnessEnhancer: Boolean,
        val supportsVirtualizer: Boolean,
        val supportsGlobalSession0Dsp: Boolean,
    )

    @Volatile
    private var cachedDspProbe: DspProbeResult? = null

    @Volatile
    private var monitoringEnabled = false

    private val _capabilitiesFlow = MutableStateFlow(TvCapabilities())
    val capabilitiesFlow: StateFlow<TvCapabilities> = _capabilitiesFlow.asStateFlow()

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

    /** Android follows the light in the room by itself. Also true if the phone doesn't say. */
    fun isAdaptiveBrightnessOn(): Boolean = runCatching {
        Settings.System.getInt(appContext.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
    }.getOrNull() != Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL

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

    init {
        refreshCapabilities(forceReprobeDsp = true)
    }

    fun refreshCapabilities(forceReprobeDsp: Boolean = false): TvCapabilities {
        val dsp = if (forceReprobeDsp || cachedDspProbe == null) {
            probeAudioDspCapabilities().also { cachedDspProbe = it }
        } else {
            cachedDspProbe!!
        }

        val lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)

        val hasOverlayPermission = Settings.canDrawOverlays(appContext)
        val hasWriteSettingsPermission = Settings.System.canWrite(appContext)

        val isVolumeFixed = audioManager?.isVolumeFixed == true
        val minVol = audioManager?.getStreamMinVolume(AudioManager.STREAM_MUSIC) ?: 0
        val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 100

        val snapshot = TvCapabilities(
            hasOverlayPermission = hasOverlayPermission,
            hasWriteSettingsPermission = hasWriteSettingsPermission,
            overlayMenuPath = TvBrandAdvisor.overlayMenuPath(),
            hasAmbientLightSensor = lightSensor != null,
            isVolumeFixed = isVolumeFixed,
            volumeStepsRange = minVol..maxVol,
            supportsDynamicsProcessing = dsp.supportsDynamicsProcessing,
            supportsHardwareEqualizer = dsp.supportsHardwareEqualizer,
            hardwareEqualizerBands = dsp.hardwareEqualizerBands,
            supportsLoudnessEnhancer = dsp.supportsLoudnessEnhancer,
            supportsVirtualizer = dsp.supportsVirtualizer,
            supportsGlobalSession0Dsp = dsp.supportsGlobalSession0Dsp,
            playsDolbyDirectly = playsDolbyDirectly(),
        )

        _capabilitiesFlow.value = snapshot
        return snapshot
    }

    @Suppress("DEPRECATION")
    private fun playsDolbyDirectly(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && runCatching {
        val film = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
            .build()
        val dolby = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_E_AC3)
            .setSampleRate(48_000)
            .setChannelMask(AudioFormat.CHANNEL_OUT_5POINT1)
            .build()
        AudioTrack.isDirectPlaybackSupported(dolby, film)
    }.getOrDefault(false)

    fun setAudioMonitoringEnabled(enabled: Boolean) {
        if (monitoringEnabled == enabled) return
        monitoringEnabled = enabled
        if (enabled) {
            audioManager?.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
        } else {
            runCatching { audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback) }
        }
    }

    private fun probeAudioDspCapabilities(): DspProbeResult {
        val descriptors = runCatching { AudioEffect.queryEffects().toList() }.getOrDefault(emptyList())
        val supportsDp = descriptors.any { it.type == AudioEffect.EFFECT_TYPE_DYNAMICS_PROCESSING }
        val supportsEq = descriptors.any { it.type == AudioEffect.EFFECT_TYPE_EQUALIZER }
        val supportsLoudness = descriptors.any { it.type == AudioEffect.EFFECT_TYPE_LOUDNESS_ENHANCER }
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
            supportsVirtualizer = supportsVirt,
            supportsGlobalSession0Dsp = session0Supported,
        )
    }
}

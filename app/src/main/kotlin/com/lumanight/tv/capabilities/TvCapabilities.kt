package com.lumanight.tv.capabilities

/**
 * Snapshot of runtime-detected hardware, OS, display, sensor, battery resilience,
 * brand guidance, and audio DSP capabilities for the current Android TV / Google TV.
 */
data class TvCapabilities(
    val hasOverlayPermission: Boolean = false,
    val supportsWriteSystemSettings: Boolean = true,
    val hasWriteSettingsPermission: Boolean = false,
    val hasSystemBrightnessKey: Boolean = false,
    val isIgnoringBatteryOptimizations: Boolean = false,
    val brandGuidance: TvBrandGuidance = TvBrandAdvisor.detect("", "", "", "", "", 33),
    val supportedHdrFormats: List<String> = emptyList(),
    val supportsLiveHdrSdrRatio: Boolean = false,
    val currentHdrSdrRatio: Float = 1.0f,
    val hasAmbientLightSensor: Boolean = false,
    val ambientSensorName: String? = null,
    val currentAmbientLux: Float? = null,
    val displayResolutionAndHz: String = "Unknown",
    val supportsWideColorGamut: Boolean = false,
    val supportsMinimalPostProcessing: Boolean = false,
    val isVolumeFixed: Boolean = false,
    val volumeStepsRange: IntRange = 0..100,
    val activeAudioOutputs: List<String> = emptyList(),
    val isHeadphoneOrBluetoothOutput: Boolean = false,
    val supportsDynamicsProcessing: Boolean = false,
    val supportsHardwareEqualizer: Boolean = false,
    val hardwareEqualizerBands: Int = 0,
    val supportsLoudnessEnhancer: Boolean = false,
    val supportsBassBoost: Boolean = false,
    val supportsVirtualizer: Boolean = false,
    val supportsGlobalSession0Dsp: Boolean = false,
    val supportsSpatializer: Boolean = false,
    val isSpatializerEnabled: Boolean = false,
    val panelDetection: PanelDetectionResult = DisplayPanelDetector.defaultResult(),
) {
    val isHdrCurrentlyActive: Boolean
        get() = supportsLiveHdrSdrRatio && currentHdrSdrRatio > 1.08f

    val supportsAnyDspEngine: Boolean
        get() = supportsDynamicsProcessing || supportsHardwareEqualizer || supportsLoudnessEnhancer

    val activeDspEngineName: String
        get() = when {
            supportsDynamicsProcessing -> "DynamicsProcessing (4-Band EQ + MBC + Limiter)"
            supportsHardwareEqualizer && supportsLoudnessEnhancer ->
                "Hardware Equalizer ($hardwareEqualizerBands-Band) + LoudnessEnhancer"
            supportsHardwareEqualizer -> "Hardware Equalizer ($hardwareEqualizerBands-Band)"
            supportsLoudnessEnhancer -> "LoudnessEnhancer"
            else -> "No Android AudioFX Engine Reported"
        }
}

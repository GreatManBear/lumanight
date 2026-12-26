package com.lumanight.tv.capabilities

/** What this TV or phone can do and has allowed. */
data class TvCapabilities(
    val hasOverlayPermission: Boolean = false,
    val hasWriteSettingsPermission: Boolean = false,
    val overlayMenuPath: String = TvBrandAdvisor.overlayMenuPath(""),
    val hasAmbientLightSensor: Boolean = false,
    val isVolumeFixed: Boolean = false,
    val volumeStepsRange: IntRange = 0..100,
    val supportsDynamicsProcessing: Boolean = false,
    val supportsHardwareEqualizer: Boolean = false,
    val hardwareEqualizerBands: Int = 0,
    val supportsLoudnessEnhancer: Boolean = false,
    val supportsVirtualizer: Boolean = false,
    val supportsGlobalSession0Dsp: Boolean = false,
    /** Apps can hand Dolby sound straight to the hardware, where no other app can change it. */
    val playsDolbyDirectly: Boolean = false,
) {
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

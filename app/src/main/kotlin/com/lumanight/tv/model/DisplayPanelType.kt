package com.lumanight.tv.model

/**
 * Physical panel characteristics and tailored night-viewing optical tuning profiles.
 */
enum class DisplayPanelProfile(
    val id: String,
    val label: String,
    val shortBadge: String,
    val nightOptimizationSummary: String,
    val hardwareCalibrationTip: String,
) {
    BALANCED_LCD(
        id = "balanced_lcd",
        label = "Standard LED / LCD",
        shortBadge = "Balanced LCD",
        nightOptimizationSummary = "Balanced anti-flash veil, warm blue-light cut & smooth dithered dimming.",
        hardwareCalibrationTip = "Lower your TV's 'Backlight' slider (not 'Brightness') in Picture Settings for deeper dark-room blacks.",
    ),
    OLED(
        id = "oled",
        label = "OLED / QD-OLED",
        shortBadge = "OLED True-Black",
        nightOptimizationSummary = "0-lift true blacks (keeps black pixels off), reduced tint floor glow, blue-subpixel saver, perimeter logo vignette (+10%), and faster 25s burn-in clock orbit.",
        hardwareCalibrationTip = "Keep OLED Pixel Luminance low at night and use the black screen when sleeping with audio on.",
    ),
    VA_MINI_LED(
        id = "va_miniled",
        label = "VA / QLED / Mini-LED",
        shortBadge = "VA Anti-Bloom",
        nightOptimizationSummary = "Tames Mini-LED subtitle/UI halo blooming (+8% anti-flash, +5% HDR spike dim), keeps a subtle shadow anti-smear cushion, and uses 0-Hz flickerless software dimming.",
        hardwareCalibrationTip = "If your VA/QLED flickers (PWM) at low hardware backlight, keep TV Backlight >= 50% and let LumaNight dim without flicker.",
    ),
    IPS_ADS(
        id = "ips",
        label = "IPS / ADS Wide-Angle LCD",
        shortBadge = "IPS Glow-Mask",
        nightOptimizationSummary = "Applies a 4-corner IPS-glow mask (+8% wider corner vignette), removes grey black-floor haze, and steps down system brightness sync (-5%) when available.",
        hardwareCalibrationTip = "IPS panels leak backlight through dark scenes — lower hardware Backlight to 15–25 to minimize silvery corner glow.",
    ),
    TN_LCD(
        id = "tn",
        label = "TN / Budget / Monitor LCD",
        shortBadge = "TN Angle-Fix",
        nightOptimizationSummary = "Applies a top-to-bottom Bed-Angle Vertical Gamma Stabilizer, 6-bit anti-banding dithering, and +10% warmth for cool-white 8000K LED backlights.",
        hardwareCalibrationTip = "When watching from bed below screen level, tilt wall/dresser TN screens slightly downward to prevent top-edge gamma inversion.",
    ),
    PROJECTOR(
        id = "projector",
        label = "Projector / Laser TV",
        shortBadge = "Projector Low-Scatter",
        nightOptimizationSummary = "Eliminates black-floor wall scatter (0 veil lift), clamps full-screen white floodlight cuts (+10% anti-flash dim), and feathers outer border spill.",
        hardwareCalibrationTip = "Switch projector light source to Eco / Quiet Mode at night to lower fan noise and reduce ambient wall reflection.",
    );

    companion object {
        fun fromId(id: String): DisplayPanelProfile =
            entries.firstOrNull { it.id == id } ?: BALANCED_LCD
    }
}

/**
 * User-selectable panel mode allowing automatic heuristic detection or explicit override.
 */
enum class DisplayPanelSelection(
    val id: String,
    val label: String,
    val shortSubtitle: String,
    val forcedProfile: DisplayPanelProfile?,
) {
    AUTO("auto", "Auto (Smart Detect)", "Model, EDID & HDR heuristics", null),
    OLED("oled", "OLED / QD-OLED", "True-black & burn-in shield", DisplayPanelProfile.OLED),
    VA_MINI_LED("va_miniled", "VA / QLED / Mini-LED", "Anti-bloom & PWM-safe", DisplayPanelProfile.VA_MINI_LED),
    IPS_ADS("ips", "IPS / ADS LCD", "Corner IPS-glow mask", DisplayPanelProfile.IPS_ADS),
    TN_LCD("tn", "TN / Budget LCD", "Bed-angle vertical stabilizer", DisplayPanelProfile.TN_LCD),
    PROJECTOR("projector", "Projector / Laser TV", "Zero wall-scatter & clamp", DisplayPanelProfile.PROJECTOR);

    companion object {
        fun fromId(id: String): DisplayPanelSelection =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

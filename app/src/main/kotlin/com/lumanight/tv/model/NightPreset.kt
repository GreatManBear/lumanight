package com.lumanight.tv.model

/**
 * Curated screen dimming, warmth, and night audio presets tailored for Android TV viewing.
 */
enum class NightPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val dimPercent: Int,
    val warmthPercent: Int,
    val dialogueBoost: Boolean,
    val nightVolumePercent: Int?,
) {
    DAYTIME_CLEAR(
        id = "daytime_clear",
        title = "Daytime Clear",
        subtitle = "No overlay • Full brightness",
        dimPercent = 0,
        warmthPercent = 0,
        dialogueBoost = false,
        nightVolumePercent = null,
    ),
    CINEMA_WARM(
        id = "cinema_warm",
        title = "Cinema Warm",
        subtitle = "15% dim • 25% warm tint",
        dimPercent = 15,
        warmthPercent = 25,
        dialogueBoost = false,
        nightVolumePercent = null,
    ),
    EVENING_COMFORT(
        id = "evening_comfort",
        title = "Evening Comfort",
        subtitle = "35% dim • 45% amber • Clear voices",
        dimPercent = 35,
        warmthPercent = 45,
        dialogueBoost = true,
        nightVolumePercent = 22,
    ),
    LATE_NIGHT(
        id = "late_night",
        title = "Late Night Bedroom",
        subtitle = "50% dim • 60% amber • Quiet audio",
        dimPercent = 50,
        warmthPercent = 60,
        dialogueBoost = true,
        nightVolumePercent = 14,
    ),
    DEEP_SLEEP(
        id = "deep_sleep",
        title = "Deep Sleep",
        subtitle = "60% dim • 75% amber • Anti-flash",
        dimPercent = 60,
        warmthPercent = 75,
        dialogueBoost = true,
        nightVolumePercent = 10,
    ),
    CUSTOM(
        id = "custom",
        title = "Custom",
        subtitle = "Your saved dim & warmth levels",
        dimPercent = 40,
        warmthPercent = 50,
        dialogueBoost = false,
        nightVolumePercent = null,
    );

    companion object {
        fun fromId(id: String): NightPreset = entries.firstOrNull { it.id == id } ?: CUSTOM

        val nightScheduleOptions: List<NightPreset> = listOf(
            CINEMA_WARM,
            EVENING_COMFORT,
            LATE_NIGHT,
            DEEP_SLEEP,
            CUSTOM,
        )
    }
}

/**
 * How strong the automatic night is. Modelled on a phone's night light: mostly a warmer picture, with little dimming.
 * Always amber, never red, and no haze: an overlay can only tint by adding light, which shows most in dark scenes.
 */
enum class AutoLevel(
    val id: String,
    val title: String,
    val subtitle: String,
    val dimPercent: Int,
    val warmthPercent: Int,
    val nightVolumePercent: Int,
) {
    GENTLE("auto_1", "Auto 1", "Gentle. A little warmer, barely darker.", 12, 24, 30),
    MEDIUM("auto_2", "Auto 2", "Medium. Warm and easy in a dim room.", 25, 34, 22),
    STRONG("auto_3", "Auto 3", "Strong. For a dark room late at night.", 40, 44, 15);

    companion object {
        fun fromId(id: String): AutoLevel = entries.firstOrNull { it.id == id } ?: GENTLE
    }
}

enum class ColorSpectrumMode(
    val id: String,
    val title: String,
    val note: String,
) {
    WARM_AMBER("warm_amber", "Amber", "like a phone's night light"),
    CANDLELIGHT("candlelight", "Candlelight", "warmer"),
    DEEP_SLEEP_RED("deep_sleep_red", "Red", "strong"),
    NEUTRAL_DIM("neutral_dim", "No color", "only darker");

    companion object {
        fun fromId(id: String): ColorSpectrumMode =
            entries.firstOrNull { it.id == id } ?: WARM_AMBER
    }
}

enum class CompressionStrength(
    val id: String,
    val label: String,
    val ratio: Float,
    val thresholdDb: Float,
) {
    OFF("off", "Off (1:1)", 1.0f, 0f),
    LIGHT("light", "Light (2:1)", 2.0f, -18f),
    MEDIUM("medium", "Medium (4:1)", 4.0f, -22f),
    HEAVY_SLEEP("heavy_sleep", "Heavy Sleep (6:1)", 6.0f, -26f),
    MAX_LEVELER("max_leveler", "Broadcast Leveler (8:1)", 8.0f, -30f);

    companion object {
        fun fromId(id: String): CompressionStrength =
            entries.firstOrNull { it.id == id } ?: HEAVY_SLEEP
    }
}

enum class SoundProfilePreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val subBassCutDb: Int,
    val lowMidDb: Int,
    val dialogueClarityDb: Int,
    val trebleSoftenDb: Int,
    val compression: CompressionStrength,
    val limiterCeilingDb: Int,
    val makeupGainDb: Int,
    val narrowSoundstage: Boolean,
) {
    SLEEP_WHISPER(
        id = "sleep_whisper",
        title = "Sleep Whisper",
        subtitle = "Heavy explosion limiter • Bass & harsh treble cut • Soft clear voices",
        subBassCutDb = -10,
        lowMidDb = -2,
        dialogueClarityDb = 4,
        trebleSoftenDb = -5,
        compression = CompressionStrength.HEAVY_SLEEP,
        limiterCeilingDb = -6,
        makeupGainDb = 4,
        narrowSoundstage = true,
    ),
    BALANCED_NIGHT(
        id = "balanced_night",
        title = "Balanced Night",
        subtitle = "Moderate compression • Gentle bass cut • Natural tone",
        subBassCutDb = -6,
        lowMidDb = -1,
        dialogueClarityDb = 3,
        trebleSoftenDb = -2,
        compression = CompressionStrength.MEDIUM,
        limiterCeilingDb = -3,
        makeupGainDb = 3,
        narrowSoundstage = false,
    ),
    CLEAR_DIALOGUE(
        id = "clear_dialogue",
        title = "Dialogue Booster",
        subtitle = "Lifts speech frequencies without darkening treble",
        subBassCutDb = -4,
        lowMidDb = -2,
        dialogueClarityDb = 6,
        trebleSoftenDb = 0,
        compression = CompressionStrength.MEDIUM,
        limiterCeilingDb = -2,
        makeupGainDb = 4,
        narrowSoundstage = false,
    ),
    APARTMENT_NO_BASS(
        id = "apartment_no_bass",
        title = "Zero-Bass Apartment",
        subtitle = "Aggressive sub-bass roll-off so walls never vibrate",
        subBassCutDb = -15,
        lowMidDb = -4,
        dialogueClarityDb = 3,
        trebleSoftenDb = -2,
        compression = CompressionStrength.HEAVY_SLEEP,
        limiterCeilingDb = -4,
        makeupGainDb = 3,
        narrowSoundstage = true,
    ),
    CUSTOM_DSP(
        id = "custom_dsp",
        title = "Custom Advanced",
        subtitle = "Your dialed EQ, compressor & limiter values",
        subBassCutDb = -6,
        lowMidDb = -2,
        dialogueClarityDb = 4,
        trebleSoftenDb = -3,
        compression = CompressionStrength.MEDIUM,
        limiterCeilingDb = -4,
        makeupGainDb = 3,
        narrowSoundstage = false,
    );

    companion object {
        fun fromId(id: String): SoundProfilePreset =
            entries.firstOrNull { it.id == id } ?: SLEEP_WHISPER
    }
}

enum class DspAttachMode(val id: String, val label: String) {
    AUTO("auto", "Auto (Global Mix if supported)"),
    GLOBAL_MIX("global_mix", "Global Output Mix (All Apps)"),
    PER_APP("per_app", "Per-App Sessions Only");

    companion object {
        fun fromId(id: String): DspAttachMode = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class SleepNoiseMode(val id: String, val label: String) {
    OFF("off", "Off"),
    SOFT_RAIN("soft_rain", "Rain"),
    OCEAN("ocean", "Ocean Waves"),
    FIREPLACE("fireplace", "Fireplace"),
    BROWN_NOISE("brown_noise", "Deep Hum");

    companion object {
        fun fromId(id: String): SleepNoiseMode = entries.firstOrNull { it.id == id } ?: OFF
    }
}

enum class DriftEndAction(
    val id: String,
    val label: String,
    val subtitle: String,
) {
    KEEP_PLAYING_WHISPER(
        id = "keep_whisper",
        label = "Keep Playing (Whisper)",
        subtitle = "Stays on softly all night at your whisper floor",
    ),
    ENGAGE_SLEEP_CURTAIN(
        id = "sleep_curtain",
        label = "Black Screen, Sound On",
        subtitle = "Turns screen 100% black while audio keeps playing",
    ),
    PAUSE_MEDIA(
        id = "pause_media",
        label = "Pause Media Playback",
        subtitle = "Pauses playback when the timer ends",
    ),
    CURTAIN_AND_PAUSE(
        id = "curtain_and_pause",
        label = "Black Screen & Pause",
        subtitle = "Turns the screen black and pauses playback",
    );

    companion object {
        fun fromId(id: String): DriftEndAction =
            entries.firstOrNull { it.id == id } ?: KEEP_PLAYING_WHISPER
    }
}

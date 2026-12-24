package com.lumanight.tv.model

/**
 * How strong a night is. Modelled on a phone's night light: a warmer picture, little dimming, black stays nearly black.
 */
enum class AutoLevel(
    val id: String,
    val title: String,
    val strength: String,
    val dimPercent: Int,
    val warmthPercent: Int,
    val nightVolumePercent: Int,
) {
    GENTLE("auto_1", "Auto 1", "Gentle", 5, 15, 35),
    MEDIUM("auto_2", "Auto 2", "Medium", 10, 25, 28),
    STRONG("auto_3", "Auto 3", "Strong", 20, 35, 20);

    companion object {
        fun fromId(id: String): AutoLevel = entries.firstOrNull { it.id == id } ?: GENTLE
    }
}

enum class CompressionStrength(
    val id: String,
    val label: String,
    val ratio: Float,
    val thresholdDb: Float,
) {
    OFF("off", "Off (1:1)", 1.0f, 0f),
    LIGHT("light", "Light (2:1)", 2.0f, -34f),
    MEDIUM("medium", "Medium (2.5:1)", 2.5f, -38f),
    HEAVY_SLEEP("heavy_sleep", "Heavy Sleep (5:1)", 5.0f, -42f),
    MAX_LEVELER("max_leveler", "Broadcast Leveler (8:1)", 8.0f, -44f);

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
        makeupGainDb = 12,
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
        makeupGainDb = 11,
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
        makeupGainDb = 14,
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
        compression = CompressionStrength.MEDIUM,
        limiterCeilingDb = -4,
        makeupGainDb = 12,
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
        makeupGainDb = 11,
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
    ),

    /** Only offered where [com.lumanight.tv.edition.DeepControls.canTurnOff] is true. */
    TURN_OFF_TV(
        id = "turn_off_tv",
        label = "Turn Off TV",
        subtitle = "Pauses playback and puts the TV in standby",
    );

    companion object {
        fun fromId(id: String): DriftEndAction =
            entries.firstOrNull { it.id == id } ?: KEEP_PLAYING_WHISPER
    }
}

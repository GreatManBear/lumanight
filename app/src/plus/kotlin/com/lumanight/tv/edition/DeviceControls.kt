package com.lumanight.tv.edition

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import com.lumanight.tv.capabilities.isTvDevice
import com.lumanight.tv.engine.ResolvedNightState
import com.lumanight.tv.scheduler.NightScheduleManager
import com.lumanight.tv.scheduler.ScheduleAlarmReceiver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** A picture setting of the TV's maker, such as the backlight. */
data class PictureValue(val key: String, val label: String, val value: Int, val changed: Boolean)

data class DeviceState(
    val canChangeSettings: Boolean = false,
    val canFindSound: Boolean = false,
    val hasNightLight: Boolean = false,
    val hasExtraDim: Boolean = false,
    val picture: List<PictureValue> = emptyList(),
    val useNightLight: Boolean = false,
    val useExtraDim: Boolean = false,
    val lowerBacklight: Boolean = false,
    val backlightPercent: Int = 60,
    val findSound: Boolean = true,
    val nightIsOn: Boolean = false,
) {
    val hasBacklight: Boolean get() = picture.any { it.key in BACKLIGHT_KEYS }
}

internal val BACKLIGHT_KEYS = listOf("picture_backlight", "backlight")

/** Only settings that go from a little to a lot. Modes and switches could leave a TV in a state that is hard to undo. */
internal val PICTURE_KEYS = mapOf(
    "picture_backlight" to "Backlight",
    "backlight" to "Backlight",
    "picture_brightness" to "Brightness",
    "picture_contrast" to "Contrast",
    "picture_saturation" to "Color",
    "picture_hue" to "Tint",
    "picture_sharpness" to "Sharpness",
)

/**
 * Changes the device's own settings with WRITE_SECURE_SETTINGS, which only a computer can grant. The value from before is
 * stored on disk before anything is touched, so it can always be put back.
 */
class DeviceControls(private val context: Context) : DeepControls {
    private val resolver = context.contentResolver
    private val choices = context.getSharedPreferences("lumanight_plus", Context.MODE_PRIVATE)
    private val beforeNight = Originals("lumanight_plus_night")
    private val beforeEdits = Originals("lumanight_plus_edits")
    private val beforeTurnOff = Originals("lumanight_plus_turn_off")
    private val isTv = context.isTvDevice()

    private val current = MutableStateFlow(DeviceState())
    val state: StateFlow<DeviceState> = current

    init {
        refresh()
    }

    fun refresh() {
        current.value = DeviceState(
            canChangeSettings = granted(Manifest.permission.WRITE_SECURE_SETTINGS),
            canFindSound = canFindSound,
            hasNightLight = systemFlag("config_nightDisplayAvailable"),
            hasExtraDim = systemFlag("config_reduceBrightColorsAvailable"),
            picture = PICTURE_KEYS.mapNotNull { (key, label) ->
                readGlobal(key)?.toIntOrNull()?.let { PictureValue(key, label, it, beforeEdits.has(key)) }
            },
            useNightLight = choices.getBoolean(NIGHT_LIGHT, false),
            useExtraDim = choices.getBoolean(EXTRA_DIM, false),
            lowerBacklight = choices.getBoolean(BACKLIGHT, false),
            backlightPercent = choices.getInt(BACKLIGHT_PERCENT, 60),
            findSound = choices.getBoolean(FIND_SOUND, true),
            nightIsOn = beforeNight.isNotEmpty(),
        )
    }

    fun setUseNightLight(on: Boolean) = choose { putBoolean(NIGHT_LIGHT, on) }
    fun setUseExtraDim(on: Boolean) = choose { putBoolean(EXTRA_DIM, on) }
    fun setLowerBacklight(on: Boolean) = choose { putBoolean(BACKLIGHT, on) }
    fun setBacklightPercent(percent: Int) = choose { putInt(BACKLIGHT_PERCENT, percent.coerceIn(10, 100)) }
    fun setFindSound(on: Boolean) = choose { putBoolean(FIND_SOUND, on) }

    private fun choose(change: android.content.SharedPreferences.Editor.() -> Unit) {
        choices.edit(action = change)
        refresh()
    }

    /** Changes the picture now and for good, until [undoPictureEdits]. */
    fun setPicture(key: String, value: Int) {
        if (key !in PICTURE_KEYS) return
        beforeEdits.change(GLOBAL, key, value.toString())
        refresh()
    }

    fun undoPictureEdits() {
        beforeEdits.restoreAll()
        refresh()
    }

    override fun apply(state: ResolvedNightState, paused: Boolean): Pair<Int, Int> {
        val layer = state.dimPercent to state.warmthPercent
        val now = current.value
        if (!granted(Manifest.permission.WRITE_SECURE_SETTINGS)) return layer
        if (!state.isFilterActive || paused) {
            release()
            return layer
        }

        var (dim, warmth) = layer
        if (now.useNightLight && now.hasNightLight && warmth > 0) {
            beforeNight.change(SECURE, NIGHT_LIGHT_COLOR, kelvin(warmth).toString())
            if (beforeNight.change(SECURE, NIGHT_LIGHT_ON, "1")) warmth = 0
        } else {
            beforeNight.restore(NIGHT_LIGHT_ON)
            beforeNight.restore(NIGHT_LIGHT_COLOR)
        }
        if (now.useExtraDim && now.hasExtraDim && dim > 0) {
            beforeNight.change(SECURE, EXTRA_DIM_LEVEL, dim.toString())
            if (beforeNight.change(SECURE, EXTRA_DIM_ON, "1")) dim = 0
        } else {
            beforeNight.restore(EXTRA_DIM_ON)
            beforeNight.restore(EXTRA_DIM_LEVEL)
        }
        for (key in BACKLIGHT_KEYS) {
            val normal = beforeNight.original(key) ?: readGlobal(key)
            val value = normal?.toIntOrNull()
            if (now.lowerBacklight && value != null && value > 0) {
                val lowered = value * (1 - (1 - now.backlightPercent / 100f) * state.systemBrightnessStrength)
                beforeNight.change(GLOBAL, key, lowered.roundToInt().coerceAtLeast(1).toString())
            } else {
                beforeNight.restore(key)
            }
        }
        if (now.nightIsOn != beforeNight.isNotEmpty()) refresh()
        return dim to warmth
    }

    override fun release() {
        if (!beforeNight.isNotEmpty()) return
        beforeNight.restoreAll()
        refresh()
    }

    override val canTurnOff: Boolean
        get() = isTv && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && granted(Manifest.permission.WRITE_SECURE_SETTINGS)

    /**
     * Android TV has a setting for going to standby when nobody has pressed a button for so long, even during a film.
     * The value is not shorter than five minutes, so that it would do little harm if it ever stayed.
     */
    override fun startTurnOff(): Boolean {
        if (!canTurnOff) return false
        wakeLater()
        return beforeTurnOff.change(SECURE, NO_BUTTON_TIMEOUT, TURN_OFF_AFTER_MILLIS.toString())
    }

    override fun endTurnOff() {
        if (beforeTurnOff.isNotEmpty()) beforeTurnOff.restoreAll()
    }

    /** If Android ends the app in the meantime, this starts it again, and starting puts the setting back. */
    private fun wakeLater() {
        val intent = Intent(context, ScheduleAlarmReceiver::class.java).setAction(NightScheduleManager.ACTION_EVALUATE_SCHEDULE)
        val later = PendingIntent.getBroadcast(
            context, TURN_OFF_REQUEST_CODE, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching {
            context.getSystemService(AlarmManager::class.java)
                .set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 2 * TURN_OFF_AFTER_MILLIS, later)
        }
    }

    override fun findSoundSessions(): Set<Int> {
        if (!current.value.findSound || !canFindSound) return emptySet()
        return runCatching {
            val process = ProcessBuilder("dumpsys", "audio").redirectErrorStream(true).start()
            val text = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor(2, TimeUnit.SECONDS)
            process.destroy()
            PlayerList.sessions(text, ownUid = context.applicationInfo.uid)
        }.getOrDefault(emptySet())
    }

    /** Android's own range differs per device: 0% is its mildest night light, 100% its warmest. */
    private fun kelvin(warmthPercent: Int): Int {
        val warmest = systemNumber("config_nightDisplayColorTemperatureMin") ?: 2_596
        val mildest = systemNumber("config_nightDisplayColorTemperatureMax") ?: 4_082
        return (mildest - (mildest - warmest) * warmthPercent / 100f).roundToInt()
    }

    /** Older versions of Android don't say which sound belongs to which player. Night Sound then goes on everything, if it may. */
    private val canFindSound: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && granted(Manifest.permission.DUMP)

    private fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun readGlobal(key: String): String? = runCatching { Settings.Global.getString(resolver, key) }.getOrNull()

    @SuppressLint("DiscouragedApi") // there is no public way to ask for these
    private fun systemFlag(name: String): Boolean {
        val id = Resources.getSystem().getIdentifier(name, "bool", "android")
        return id != 0 && runCatching { Resources.getSystem().getBoolean(id) }.getOrDefault(false)
    }

    @SuppressLint("DiscouragedApi")
    private fun systemNumber(name: String): Int? {
        val id = Resources.getSystem().getIdentifier(name, "integer", "android")
        return if (id == 0) null else runCatching { Resources.getSystem().getInteger(id) }.getOrNull()
    }

    /** Settings that were changed, with their values from before. On disk, so a crash can't lose them. */
    private inner class Originals(file: String) {
        private val saved = context.getSharedPreferences(file, Context.MODE_PRIVATE)

        fun has(key: String) = saved.contains(key)
        fun isNotEmpty() = saved.all.isNotEmpty()

        fun original(key: String): String? =
            saved.getString(key, null)?.substringAfter(' ')?.takeIf { it != UNSET }

        fun change(table: String, key: String, value: String): Boolean {
            val before = read(table, key)
            if (before == value && has(key)) return true
            if (!has(key)) saved.edit(commit = true) { putString(key, "$table ${before ?: UNSET}") }
            val changed = write(table, key, value)
            if (!changed && read(table, key) == before) saved.edit { remove(key) }
            return changed
        }

        fun restore(key: String) {
            val entry = saved.getString(key, null) ?: return
            val value = entry.substringAfter(' ')
            if (write(entry.substringBefore(' '), key, value.takeIf { it != UNSET })) saved.edit(commit = true) { remove(key) }
        }

        fun restoreAll() = saved.all.keys.toList().forEach(::restore)

        private fun read(table: String, key: String): String? = runCatching {
            if (table == SECURE) Settings.Secure.getString(resolver, key) else Settings.Global.getString(resolver, key)
        }.getOrNull()

        private fun write(table: String, key: String, value: String?): Boolean = runCatching {
            if (table == SECURE) Settings.Secure.putString(resolver, key, value) else Settings.Global.putString(resolver, key, value)
        }.getOrDefault(false)
    }

    private companion object {
        const val SECURE = "secure"
        const val GLOBAL = "global"
        const val UNSET = "-"
        const val NO_BUTTON_TIMEOUT = "attentive_timeout"
        const val TURN_OFF_AFTER_MILLIS = 300_000L
        const val TURN_OFF_REQUEST_CODE = 4203
        const val NIGHT_LIGHT = "use_night_light"
        const val EXTRA_DIM = "use_extra_dim"
        const val BACKLIGHT = "lower_backlight"
        const val BACKLIGHT_PERCENT = "backlight_percent"
        const val FIND_SOUND = "find_sound"
        const val NIGHT_LIGHT_ON = "night_display_activated"
        const val NIGHT_LIGHT_COLOR = "night_display_color_temperature"
        const val EXTRA_DIM_ON = "reduce_bright_colors_activated"
        const val EXTRA_DIM_LEVEL = "reduce_bright_colors_level"
    }
}

/** Reads the list of players in "dumpsys audio". */
internal object PlayerList {
    private val player = Regex("""AudioPlaybackConfiguration .*?u/pid:(\d+)/\d+ state:(\w+) .*?usage=(\w+) .*?sessionId:(\d+)""")
    private val films = setOf("USAGE_MEDIA", "USAGE_GAME", "USAGE_UNKNOWN")

    fun sessions(dump: String, ownUid: Int): Set<Int> = player.findAll(dump).mapNotNull { match ->
        val (uid, state, usage, session) = match.destructured
        session.toInt().takeIf { state == "started" && usage in films && uid.toInt() != ownUid && it > 0 }
    }.toSet()
}

package com.lumanight.tv.remote

import com.lumanight.tv.LumaNightApplication
import com.lumanight.tv.engine.AutoSleepResolver
import com.lumanight.tv.engine.CapabilityFlags
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.AutoLevel
import com.lumanight.tv.model.DriftEndAction
import com.lumanight.tv.model.ScheduleRepeat
import com.lumanight.tv.model.SleepNoiseMode
import com.lumanight.tv.scheduler.formatTimeOfDay
import com.lumanight.tv.scheduler.nightStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** What the phone page can see and change. Called on the server's own threads, so waiting here is fine. */
internal class RemoteCommands(private val app: LumaNightApplication) {

    private fun <T> onMain(work: suspend () -> T): T = runBlocking(Dispatchers.Main) { withTimeout(4_000L) { work() } }

    fun state(): String = onMain {
        val settings = app.settingsRepository.settingsFlow.first()
        val night = app.evaluateNow(settings)
        val resolved = AutoSleepResolver.resolveEffectiveState(
            settings, night, CapabilityFlags(), System.currentTimeMillis(),
        )
        val (dim, warmth) = settings.nightLevels
        val fixedHours = !settings.useSolarSchedule && settings.scheduleRepeat == ScheduleRepeat.EVERY_NIGHT
        remoteJson(
            "allowed" to app.overlayManager.hasOverlayPermission(),
            "auto" to settings.scheduleEnabled,
            "on" to night.effectiveEnabled,
            "black" to app.overlayManager.isCurtainActiveFlow.value,
            "status" to nightStatus(app, settings, night),
            "level" to if (settings.autoModeEnabled) settings.autoLevel.id else "",
            "dim" to dim,
            "warmth" to warmth,
            "sound" to if (settings.autoAmbientBedEnabled) settings.sleepNoiseModeId else SleepNoiseMode.OFF.id,
            "soundLevel" to settings.sleepNoiseLevelPercent,
            "voices" to settings.autoNightSoundEnabled,
            "quiet" to settings.autoVolumeDriftEnabled,
            "timer" to (resolved.driftRemainingMinutes ?: 0),
            "timerEnd" to settings.driftEndActionId,
            "fixedHours" to fixedHours,
            "start" to settings.nightStartMinutes,
            "end" to settings.dayStartMinutes,
            "soft" to if (settings.eveningStageEnabled) {
                "Starts softly at ${formatTimeOfDay(app, settings.eveningStartMinutes)}, before full strength."
            } else {
                ""
            },
        )
    }

    /** False for anything unknown or out of range. */
    fun change(key: String, value: String): Boolean = onMain {
        val number = value.toIntOrNull()
        val on = value == "1"
        val repository = app.settingsRepository
        when (key) {
            "auto" -> app.setAutoNight(on)
            "on" -> app.setFilterByHand(on)
            "black" -> if (on) return@onMain app.showBlackScreen() else app.hideBlackScreen()
            "level" -> app.chooseAutoLevel(AutoLevel.entries.firstOrNull { it.id == value } ?: return@onMain false)
            "dim" -> app.chooseNightLevels(dimPercent = number.within(0..AppSettings.MAX_DIM_PERCENT) ?: return@onMain false)
            "warmth" ->
                app.chooseNightLevels(warmthPercent = number.within(0..AppSettings.MAX_WARMTH_PERCENT) ?: return@onMain false)
            "sound" -> app.chooseSleepSound(SleepNoiseMode.entries.firstOrNull { it.id == value } ?: return@onMain false)
            "soundLevel" -> {
                val range = AppSettings.MIN_NOISE_LEVEL_PERCENT..AppSettings.MAX_NOISE_LEVEL_PERCENT
                repository.setSleepNoiseLevelPercent(number.within(range) ?: return@onMain false)
                app.previewSound()
            }
            "voices" -> repository.setAutoNightSoundEnabled(on)
            "quiet" -> repository.setAutoVolumeDriftEnabled(on)
            "timer" -> {
                val minutes = number.within(0..AppSettings.MAX_DRIFT_DURATION_MINUTES) ?: return@onMain false
                if (minutes == 0) repository.cancelSleepDrift() else app.startSleepTimer(minutes)
            }
            "extend" -> repository.extendSleepDrift(AppSettings.DRIFT_EXTEND_MINUTES)
            "timerEnd" -> repository.setDriftEndAction(
                DriftEndAction.entries.firstOrNull { it.id == value } ?: return@onMain false,
            )
            "start" -> repository.setNightStartMinutes(number.within(0..1439) ?: return@onMain false)
            "end" -> repository.setDayStartMinutes(number.within(0..1439) ?: return@onMain false)
            "preview" -> app.previewPicture()
            else -> return@onMain false
        }
        app.settingsChanged()
        true
    }

    private fun Int?.within(range: IntRange): Int? = this?.takeIf { it in range }
}

/** Numbers, yes/no and text only, which is all the phone page needs. */
internal fun remoteJson(vararg fields: Pair<String, Any>): String =
    fields.joinToString(",", prefix = "{", postfix = "}") { (name, value) ->
        val text = if (value is String) "\"" + value.map(::escaped).joinToString("") + "\"" else value.toString()
        "\"$name\":$text"
    }

private fun escaped(char: Char): String = when {
    char == '"' || char == '\\' -> "\\$char"
    char < ' ' || char == '<' -> "\\u%04x".format(char.code)
    else -> char.toString()
}

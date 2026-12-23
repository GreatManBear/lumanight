package com.lumanight.tv.model

import java.time.DayOfWeek

/** How the nightly hours repeat over the week. */
enum class ScheduleRepeat(val id: String, val label: String) {
    EVERY_NIGHT("every", "Every night"),
    WEEKDAYS_AND_WEEKEND("week", "Weekdays + weekend"),
    PICK_NIGHTS("pick", "Pick nights"),
    ;

    companion object {
        fun fromId(id: String): ScheduleRepeat = entries.firstOrNull { it.id == id } ?: EVERY_NIGHT
    }
}

/** One night's hours. A night is named after the evening it starts, so Friday's night ends on Saturday morning. */
data class NightPlan(
    val enabled: Boolean,
    val startMinutes: Int,
    val endMinutes: Int,
)

/** Seven [NightPlan]s, Monday first, stored as one short text such as "1,1350,420;0,1350,420;...". */
object NightPicks {
    private const val MINUTES_PER_DAY = 24 * 60

    fun encode(nights: List<NightPlan>): String =
        nights.joinToString(";") { "${if (it.enabled) 1 else 0},${it.startMinutes},${it.endMinutes}" }

    /** Null when nothing (or something unreadable) is stored. */
    fun decode(text: String?): List<NightPlan>? = text?.split(";")
        ?.mapNotNull { night ->
            val parts = night.split(",").mapNotNull { it.toIntOrNull() }
            if (parts.size == 3 && parts[1] in 0 until MINUTES_PER_DAY && parts[2] in 0 until MINUTES_PER_DAY) {
                NightPlan(parts[0] == 1, parts[1], parts[2])
            } else {
                null
            }
        }
        ?.takeIf { it.size == 7 }
}

/** Going to bed on Friday and Saturday means sleeping in the next morning. */
val DayOfWeek.isWeekendNight: Boolean get() = this == DayOfWeek.FRIDAY || this == DayOfWeek.SATURDAY

/** A dim, warmth and color the person saved under their own name. */
data class SavedLook(
    val name: String,
    val dimPercent: Int,
    val warmthPercent: Int,
    val spectrumId: String,
)

object SavedLooks {
    const val MAX_COUNT = 8
    const val MAX_NAME_LENGTH = 20

    fun cleanName(name: String): String =
        name.replace(Regex("\\s+"), " ").trim().take(MAX_NAME_LENGTH).trim()

    /** One look per line, name last, so a name may contain anything except a line break. */
    fun encode(looks: List<SavedLook>): String =
        looks.joinToString("\n") { "${it.dimPercent}|${it.warmthPercent}|${it.spectrumId}|${it.name}" }

    fun decode(text: String?): List<SavedLook> = text.orEmpty().lines().mapNotNull { line ->
        val parts = line.split("|", limit = 4)
        val dim = parts.getOrNull(0)?.toIntOrNull()
        val warmth = parts.getOrNull(1)?.toIntOrNull()
        if (parts.size < 4 || dim == null || warmth == null || parts[3].isBlank()) return@mapNotNull null
        SavedLook(
            name = parts[3],
            dimPercent = dim.coerceIn(0, AppSettings.MAX_DIM_PERCENT),
            warmthPercent = warmth.coerceIn(0, AppSettings.MAX_WARMTH_PERCENT),
            spectrumId = ColorSpectrumMode.fromId(parts[2]).id,
        )
    }.take(MAX_COUNT)

    /** "My look 1", "My look 2"... for TVs, where typing a name with a remote is no fun. */
    fun nextName(looks: List<SavedLook>): String =
        generateSequence(1) { it + 1 }.map { "My look $it" }.first { name -> looks.none { it.name == name } }
}

/** The picture settings a person can set by hand. */
data class ManualLevels(
    val dimPercent: Int,
    val warmthPercent: Int,
    val spectrum: ColorSpectrumMode,
    val antiFlashPercent: Int,
    val edgeVignettePercent: Int,
)

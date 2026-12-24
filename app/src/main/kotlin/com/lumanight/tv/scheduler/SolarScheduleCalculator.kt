package com.lumanight.tv.scheduler

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/** Minutes after midnight on the clock of that place, so daylight saving time is included. */
data class SunTimes(val sunsetMinutes: Int, val sunriseMinutes: Int)

/**
 * Sunset and sunrise for the main city of a time zone, with NOAA's general solar position equations. Needs no location
 * and no internet. Elsewhere in a wide time zone the real times differ, which the "before or after sunset" setting covers.
 */
object SolarScheduleCalculator {
    // The sun's upper edge at the horizon, including how the air bends its light.
    private const val SUNSET_ZENITH_DEGREES = 90.833
    private const val FALLBACK_LATITUDE = 38.0

    // Far north and south the sun can set after midnight or not at all. The filter still keeps sensible hours there.
    private val SUNSET_LIMITS = 15 * 60 + 30..22 * 60 + 30
    private val SUNRISE_LIMITS = 4 * 60..9 * 60 + 30

    fun sunTimes(date: LocalDate, zone: ZoneId): SunTimes {
        val (latitude, longitude) = ZoneCoordinates.find(zone.id) ?: (FALLBACK_LATITUDE to standardLongitude(date, zone))
        val yearAngle = 2 * PI / 365 * (date.dayOfYear - 0.5)
        val sundialMinutes = 229.18 * (
            0.000075 + 0.001868 * cos(yearAngle) - 0.032077 * sin(yearAngle) -
                0.014615 * cos(2 * yearAngle) - 0.040849 * sin(2 * yearAngle)
            )
        val declination = 0.006918 - 0.399912 * cos(yearAngle) + 0.070257 * sin(yearAngle) -
            0.006758 * cos(2 * yearAngle) + 0.000907 * sin(2 * yearAngle) -
            0.002697 * cos(3 * yearAngle) + 0.00148 * sin(3 * yearAngle)

        val latitudeRad = Math.toRadians(latitude)
        val cosHalfDay = cos(Math.toRadians(SUNSET_ZENITH_DEGREES)) / (cos(latitudeRad) * cos(declination)) -
            tan(latitudeRad) * tan(declination)
        val halfDayMinutes = Math.toDegrees(acos(cosHalfDay.coerceIn(-1.0, 1.0))) * 4
        val noonUtcMinutes = 12 * 60 - 4 * longitude - sundialMinutes

        // Asked separately for evening and morning, because the clocks can change in between.
        val sunset = noonUtcMinutes + halfDayMinutes + clockOffsetMinutes(date, LocalTime.of(18, 0), zone)
        val sunrise = noonUtcMinutes - halfDayMinutes + clockOffsetMinutes(date, LocalTime.of(6, 0), zone)
        return SunTimes(
            sunsetMinutes = sunset.roundToInt().coerceIn(SUNSET_LIMITS),
            sunriseMinutes = sunrise.roundToInt().coerceIn(SUNRISE_LIMITS),
        )
    }

    private fun clockOffsetMinutes(date: LocalDate, time: LocalTime, zone: ZoneId): Int =
        date.atTime(time).atZone(zone).offset.totalSeconds / 60

    /** Zones without a place, such as "GMT+3": the middle of the strip of the earth that uses that time. */
    private fun standardLongitude(date: LocalDate, zone: ZoneId): Double =
        zone.rules.getStandardOffset(date.atStartOfDay(zone).toInstant()).totalSeconds / 240.0
}

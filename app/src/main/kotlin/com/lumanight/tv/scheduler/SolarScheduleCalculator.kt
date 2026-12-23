package com.lumanight.tv.scheduler

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

enum class LatitudeZone(
    val id: String,
    val label: String,
    val latitudeDeg: Double,
) {
    AUTO_TIMEZONE("auto_tz", "Auto (TV Timezone)", 38.0),
    NORTH_HIGH("north_high", "Northern (50°N)", 50.0),
    NORTH_MID("north_mid", "Mid-North (38°N)", 38.0),
    TROPICAL("tropical", "Tropical (12°N)", 12.0),
    SOUTH_MID("south_mid", "Southern (34°S)", -34.0);

    companion object {
        fun fromId(id: String): LatitudeZone = entries.firstOrNull { it.id == id } ?: AUTO_TIMEZONE
    }
}

/**
 * Zero-permission, zero-network seasonal sunset & sunrise estimator based on day-of-year
 * and TV timezone / latitude band.
 */
object SolarScheduleCalculator {
    private const val SOLAR_NOON_MINUTES = 12 * 60 + 15 // 12:15 PM average local solar noon

    fun resolveLatitudeDegrees(zoneBand: LatitudeZone, timeZoneId: String): Double =
        if (zoneBand == LatitudeZone.AUTO_TIMEZONE) {
            estimateLatitudeFromTimeZone(timeZoneId)
        } else {
            zoneBand.latitudeDeg
        }

    fun estimateLatitudeFromTimeZone(zoneId: String): Double {
        val z = zoneId.lowercase()
        return when {
            z.contains("london") || z.contains("dublin") || z.contains("edinburgh") -> 51.5
            z.contains("berlin") || z.contains("paris") || z.contains("amsterdam") ||
                z.contains("warsaw") || z.contains("stockholm") || z.contains("oslo") -> 51.0
            z.contains("madrid") || z.contains("rome") || z.contains("athens") -> 41.0
            z.contains("toronto") || z.contains("montreal") || z.contains("vancouver") -> 45.0
            z.contains("new_york") || z.contains("detroit") || z.contains("boston") -> 41.0
            z.contains("chicago") || z.contains("denver") -> 40.0
            z.contains("los_angeles") || z.contains("phoenix") -> 34.0
            z.contains("tokyo") || z.contains("seoul") -> 36.0
            z.contains("singapore") || z.contains("bangkok") || z.contains("jakarta") -> 8.0
            z.contains("australia/") || z.contains("auckland") -> -34.0
            z.contains("sao_paulo") || z.contains("buenos_aires") || z.contains("argentina") ||
                z.contains("santiago") -> -31.0
            z.contains("johannesburg") || z.contains("cape_town") -> -30.0
            else -> 38.0
        }
    }

    /**
     * Returns `(sunsetMinutesOfDay, sunriseMinutesOfDay)` for the given day of year (1..366)
     * and latitude in degrees.
     */
    fun computeSunsetAndSunriseMinutes(
        dayOfYear: Int,
        latitudeDeg: Double,
    ): Pair<Int, Int> {
        val clampedDay = dayOfYear.coerceIn(1, 366)
        val clampedLatRad = Math.toRadians(latitudeDeg.coerceIn(-60.0, 60.0))
        val declinationRad = 0.409 * sin((2.0 * PI * (clampedDay - 81)) / 365.0)
        val cosOmega = (-tan(clampedLatRad) * tan(declinationRad)).coerceIn(-0.85, 0.85)
        val halfDayMinutes = ((Math.toDegrees(acos(cosOmega)) / 15.0) * 60.0).roundToInt()

        val sunsetMinutes = (SOLAR_NOON_MINUTES + halfDayMinutes).coerceIn(15 * 60 + 30, 22 * 60 + 30)
        val sunriseMinutes = (SOLAR_NOON_MINUTES - halfDayMinutes).coerceIn(4 * 60, 9 * 60 + 30)
        return sunsetMinutes to sunriseMinutes
    }
}

package com.lumanight.tv.scheduler

import com.lumanight.tv.model.AppSettings
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SolarScheduleCalculatorTest {

    @Test
    fun northernHemisphere_winterSunsetEarlierAndSunriseLaterThanSummer() {
        val (winterSunset, winterSunrise) = SolarScheduleCalculator.computeSunsetAndSunriseMinutes(
            dayOfYear = 355, // Dec 21
            latitudeDeg = 45.0,
        )
        val (summerSunset, summerSunrise) = SolarScheduleCalculator.computeSunsetAndSunriseMinutes(
            dayOfYear = 172, // Jun 21
            latitudeDeg = 45.0,
        )

        assertTrue("Winter sunset ($winterSunset) should be earlier than summer ($summerSunset)", winterSunset < summerSunset)
        assertTrue("Winter sunrise ($winterSunrise) should be later than summer ($summerSunrise)", winterSunrise > summerSunrise)
    }

    @Test
    fun southernHemisphere_seasonsAreInverted() {
        val (decSunset, _) = SolarScheduleCalculator.computeSunsetAndSunriseMinutes(
            dayOfYear = 355, // Dec summer in south
            latitudeDeg = -34.0,
        )
        val (junSunset, _) = SolarScheduleCalculator.computeSunsetAndSunriseMinutes(
            dayOfYear = 172, // Jun winter in south
            latitudeDeg = -34.0,
        )

        assertTrue("December sunset ($decSunset) should be later than June ($junSunset) in Southern hemisphere", decSunset > junSunset)
    }

    @Test
    fun scheduleCalculator_usesSolarBoundariesWhenEnabled() {
        val settings = AppSettings(
            scheduleEnabled = true,
            useSolarSchedule = true,
            latitudeZoneId = LatitudeZone.NORTH_HIGH.id,
            solarSunsetOffsetMinutes = -15,
            fadeDurationMinutes = 0,
        )
        // Dec 21 at 50N -> sunset is ~4:15 PM - 15m offset = ~4:00 PM
        val boundaries = ScheduleCalculator.resolveBoundaries(
            settings = settings,
            dayOfYear = 355,
            zoneId = "Europe/London",
        )
        assertTrue(boundaries.eveningStartMinutes < 17 * 60)

        val atFivePm = ScheduleCalculator.evaluateSchedule(
            now = ZonedDateTime.of(2026, 12, 21, 17, 30, 0, 0, ZoneId.of("Europe/London")),
            settings = settings,
        )
        assertTrue(atFivePm.effectiveEnabled)
    }
}

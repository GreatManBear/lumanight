package com.lumanight.tv.scheduler

import com.lumanight.tv.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class SolarScheduleCalculatorTest {
    private val june = LocalDate.of(2026, 6, 21)
    private val december = LocalDate.of(2026, 12, 21)

    private fun sun(zone: String, date: LocalDate) = SolarScheduleCalculator.sunTimes(date, ZoneId.of(zone))

    private fun assertClock(expected: String, minutes: Int) {
        val (hour, minute) = expected.split(':').map(String::toInt)
        assertEquals("expected about $expected", (hour * 60 + minute).toDouble(), minutes.toDouble(), 3.0)
    }

    /** Published almanac times. */
    @Test
    fun matchesTheAlmanac() {
        assertClock("20:31", sun("America/New_York", june).sunsetMinutes)
        assertClock("5:25", sun("America/New_York", june).sunriseMinutes)
        assertClock("16:32", sun("America/New_York", december).sunsetMinutes)
        assertClock("21:21", sun("Europe/London", june).sunsetMinutes)
        assertClock("15:53", sun("Europe/London", december).sunsetMinutes)
        assertClock("8:04", sun("Europe/London", december).sunriseMinutes)
        assertClock("21:48", sun("Europe/Madrid", june).sunsetMinutes)
        assertClock("19:00", sun("Asia/Tokyo", june).sunsetMinutes)
        assertClock("16:54", sun("Australia/Sydney", june).sunsetMinutes)
        assertClock("20:05", sun("Australia/Sydney", december).sunsetMinutes)
    }

    @Test
    fun jumpsWithTheClocks() {
        val before = sun("America/New_York", LocalDate.of(2026, 3, 7)).sunsetMinutes
        val after = sun("America/New_York", LocalDate.of(2026, 3, 8)).sunsetMinutes
        assertEquals(61.0, (after - before).toDouble(), 1.0)
    }

    @Test
    fun oldNamesAndPlainOffsetsWork() {
        assertEquals(sun("America/Los_Angeles", june), sun("US/Pacific", june))
        assertEquals(sun("Asia/Kolkata", june), sun("Asia/Calcutta", june))
        assertTrue(sun("GMT+03:00", december).sunsetMinutes in 16 * 60..18 * 60)
        assertTrue(sun("UTC", december).sunsetMinutes in 16 * 60..18 * 60)
    }

    @Test
    fun everyZoneAndDayGivesASensibleNight() {
        val regions = Regex("(Africa|America|Asia|Atlantic|Australia|Europe|Indian|Pacific)/.+")
        val missing = ZoneId.getAvailableZoneIds().filter { it.matches(regions) && ZoneCoordinates.find(it) == null }
        assertEquals(emptyList<String>(), missing)
        assertNotNull(ZoneCoordinates.find("Arctic/Longyearbyen"))

        val tv = AppSettings(scheduleEnabled = true, useSolarSchedule = true)
        for (id in ZoneId.getAvailableZoneIds()) for (week in 0L..52L) {
            val hours = ScheduleCalculator.resolveBoundaries(tv, LocalDate.of(2026, 1, 1).plusWeeks(week), ZoneId.of(id))
            assertTrue(id, hours.eveningStartMinutes in 930..1350)
            assertTrue(id, hours.dayStartMinutes in 240..570)
            assertTrue(id, hours.nightStartMinutes in 21 * 60 + 30..23 * 60)
        }
    }

    @Test
    fun fullStrengthStaysNearBedtimeAllYear() {
        val tv = AppSettings(scheduleEnabled = true, useSolarSchedule = true)
        val madrid = ZoneId.of("Europe/Madrid")
        assertEquals(23 * 60, ScheduleCalculator.resolveBoundaries(tv, june, madrid).nightStartMinutes)
        assertEquals(21 * 60 + 30, ScheduleCalculator.resolveBoundaries(tv, december, madrid).nightStartMinutes)
        val spring = ScheduleCalculator.resolveBoundaries(tv, LocalDate.of(2026, 4, 5), madrid)
        assertEquals(120, spring.nightStartMinutes - spring.eveningStartMinutes)
    }

    @Test
    fun scheduleFollowsSunsetWithTheChosenHeadStart() {
        val london = ZoneId.of("Europe/London")
        val settings = AppSettings(
            scheduleEnabled = true,
            useSolarSchedule = true,
            solarSunsetOffsetMinutes = -15,
            fadeDurationMinutes = 0,
        )
        fun on(hour: Int, minute: Int) = ScheduleCalculator.evaluateSchedule(
            now = ZonedDateTime.of(2026, 12, 21, hour, minute, 0, 0, london),
            settings = settings,
        ).effectiveEnabled
        assertEquals(listOf(false, true), listOf(on(15, 30), on(15, 45)))
    }
}

package com.gogogo.appgo

import com.gogogo.appgo.domain.weather.DaylightUrgency
import com.gogogo.appgo.domain.weather.DaylightWindow
import com.gogogo.appgo.domain.weather.DaylightWindowCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class DaylightStatusTest {

    @Test
    fun evaluateStatus_coversSunriseComfortableApproachingEtaAndAfterSunset() {
        val zone = ZoneId.of("Asia/Shanghai")
        val day = LocalDate.of(2027, 1, 2)
        val sunriseMs = day.atTime(7, 30).atZone(zone).toInstant().toEpochMilli()
        val sunsetMs = day.atTime(17, 0).atZone(zone).toInstant().toEpochMilli()
        val win = DaylightWindow(
            civilDawnMillis = sunriseMs - 28 * 60_000L,
            sunriseMillis = sunriseMs,
            morningGoldenEndMillis = sunriseMs + 45 * 60_000L,
            solarNoonMillis = day.atTime(12, 15).atZone(zone).toInstant().toEpochMilli(),
            solarNoonElevationDeg = 27f,
            eveningGoldenStartMillis = sunsetMs - 45 * 60_000L,
            sunsetMillis = sunsetMs,
            civilDuskMillis = sunsetMs + 28 * 60_000L,
            daylightMinutes = 570,
        )

        val beforeSr = DaylightWindowCalculator.evaluateStatus(win, sunriseMs - 90 * 60_000L, zoneId = zone)
        assertNotNull(beforeSr)
        assertEquals(DaylightUrgency.BEFORE_SUNRISE, beforeSr?.urgency)
        assertEquals("1h30m", beforeSr?.formatCompactDuration())

        val midday = DaylightWindowCalculator.evaluateStatus(win, day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(), zoneId = zone)
        assertEquals(DaylightUrgency.COMFORTABLE, midday?.urgency)
        assertEquals(300, midday?.minutesUntilEvent)

        // Comfortable daylight clock, BUT ETA is 6 hours -> arrives after sunset -> APPROACHING_SUNSET alert!
        val lateEta = DaylightWindowCalculator.evaluateStatus(
            win,
            day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(),
            etaRemainingSeconds = 6L * 3600L,
            zoneId = zone,
        )
        assertEquals(DaylightUrgency.APPROACHING_SUNSET, lateEta?.urgency)
        assertTrue((lateEta?.etaMarginMinutes ?: 0) < 0)

        val nearSunset = DaylightWindowCalculator.evaluateStatus(win, sunsetMs - 40 * 60_000L, zoneId = zone)
        assertEquals(DaylightUrgency.APPROACHING_SUNSET, nearSunset?.urgency)
        assertEquals("40m", nearSunset?.formatCompactDuration())

        val dark = DaylightWindowCalculator.evaluateStatus(win, sunsetMs + 20 * 60_000L, zoneId = zone)
        assertEquals(DaylightUrgency.AFTER_SUNSET, dark?.urgency)
    }
}

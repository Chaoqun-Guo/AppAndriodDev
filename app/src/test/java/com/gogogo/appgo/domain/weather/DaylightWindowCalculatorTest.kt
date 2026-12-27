package com.gogogo.appgo.domain.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class DaylightWindowCalculatorTest {

    @Test
    fun beijingWinterSolsticeWeekProducesOrderedDaylightWindows() {
        val zone = ZoneId.of("Asia/Shanghai")
        val date = LocalDate.of(2026, 12, 27)
        val w = DaylightWindowCalculator.compute(39.9042, 116.4074, date, zone)

        assertNotNull(w.civilDawnMillis)
        assertNotNull(w.sunriseMillis)
        assertNotNull(w.morningGoldenEndMillis)
        assertNotNull(w.solarNoonMillis)
        assertNotNull(w.eveningGoldenStartMillis)
        assertNotNull(w.sunsetMillis)
        assertNotNull(w.civilDuskMillis)

        assertTrue(w.civilDawnMillis!! < w.sunriseMillis!!)
        assertTrue(w.sunriseMillis!! < w.morningGoldenEndMillis!!)
        assertTrue(w.morningGoldenEndMillis!! < w.solarNoonMillis!!)
        assertTrue(w.solarNoonMillis!! < w.eveningGoldenStartMillis!!)
        assertTrue(w.eveningGoldenStartMillis!! < w.sunsetMillis!!)
        assertTrue(w.sunsetMillis!! < w.civilDuskMillis!!)

        // Beijing winter daylight is ~9h20m (560 min ± 15 min)
        assertTrue("Expected ~9.3h daylight, got ${w.daylightMinutes}m", w.daylightMinutes in 545..575)
        // Winter solar noon elevation at 39.9°N is ~26.7°
        assertEquals(26.7f, w.solarNoonElevationDeg, 1.5f)
    }

    @Test
    fun summerDaylightExceedsWinterDaylightAtMidLatitudes() {
        val zone = ZoneId.of("Asia/Shanghai")
        val winter = DaylightWindowCalculator.compute(39.9042, 116.4074, LocalDate.of(2026, 12, 21), zone)
        val summer = DaylightWindowCalculator.compute(39.9042, 116.4074, LocalDate.of(2026, 6, 21), zone)
        assertTrue(summer.daylightMinutes > winter.daylightMinutes + 300)
        assertTrue(summer.solarNoonElevationDeg > 70f)
    }
}

package com.gogogo.appgo

import com.gogogo.appgo.domain.weather.MoonPhaseCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MoonPhaseCalculatorTest {

    @Test
    fun compute_identifiesNewAndFullMoonAccurately() {
        val newMoonMs = Instant.parse("2000-01-06T18:14:00Z").toEpochMilli()
        val newMoon = MoonPhaseCalculator.compute(newMoonMs)
        assertEquals("新月", newMoon.phaseName)
        assertEquals(0, newMoon.illuminationPercent)

        val fullMoonMs = newMoonMs + (14.765 * 86_400_000L).toLong()
        val fullMoon = MoonPhaseCalculator.compute(fullMoonMs)
        assertEquals("满月", fullMoon.phaseName)
        assertTrue(fullMoon.illuminationPercent >= 98)
    }

    @Test
    fun formatGoldenHourWindow_computesSunriseAndSunsetBands() {
        val window = MoonPhaseCalculator.formatGoldenHourWindow("07:34", "16:54")
        assertNotNull(window)
        assertEquals("07:34–08:34", window!!.first)
        assertEquals("15:54–16:54", window.second)
    }
}

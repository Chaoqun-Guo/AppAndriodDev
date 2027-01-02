package com.gogogo.appgo.domain.safety

import org.junit.Assert.assertEquals
import org.junit.Test

class BarometricTrendAnalyzerSensitivityTest {

    @Test
    fun respectsHighStandardAndConservativeStormThresholds() {
        val baseMs = 1_700_000_000_000L
        val threeHoursMs = 3 * 60 * 60_000L
        // Drop of 3.5 hPa over 3 hours:
        // HIGH (storm >= 3.0) -> STORM_ALERT
        // STANDARD (warn >= 2.0, storm >= 4.0) -> FALLING_WARN
        // CONSERVATIVE (warn >= 3.0, storm >= 6.0) -> FALLING_WARN
        val samples = listOf(
            BaroSample(baseMs, 1015.0f),
            BaroSample(baseMs + threeHoursMs, 1011.5f),
        )
        assertEquals(
            BaroTrendLevel.STORM_ALERT,
            BarometricTrendAnalyzer.analyze(samples, baseMs + threeHoursMs, BaroStormSensitivity.HIGH).level,
        )
        assertEquals(
            BaroTrendLevel.FALLING_WARN,
            BarometricTrendAnalyzer.analyze(samples, baseMs + threeHoursMs, BaroStormSensitivity.STANDARD).level,
        )
        assertEquals(
            BaroTrendLevel.FALLING_WARN,
            BarometricTrendAnalyzer.analyze(samples, baseMs + threeHoursMs, BaroStormSensitivity.CONSERVATIVE).level,
        )

        // Drop of 4.5 hPa over 3 hours:
        // STANDARD -> STORM_ALERT, CONSERVATIVE -> FALLING_WARN
        val steeper = listOf(
            BaroSample(baseMs, 1015.0f),
            BaroSample(baseMs + threeHoursMs, 1010.5f),
        )
        assertEquals(
            BaroTrendLevel.STORM_ALERT,
            BarometricTrendAnalyzer.analyze(steeper, baseMs + threeHoursMs, BaroStormSensitivity.STANDARD).level,
        )
        assertEquals(
            BaroTrendLevel.FALLING_WARN,
            BarometricTrendAnalyzer.analyze(steeper, baseMs + threeHoursMs, BaroStormSensitivity.CONSERVATIVE).level,
        )
    }
}

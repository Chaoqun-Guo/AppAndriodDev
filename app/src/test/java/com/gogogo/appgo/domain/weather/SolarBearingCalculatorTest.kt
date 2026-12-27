package com.gogogo.appgo.domain.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SolarBearingCalculatorTest {

    @Test
    fun beijingSolarNoonFacesSouth() {
        // Beijing ~116.3E -> solar noon around 04:15 UTC
        val noonUtc = Instant.parse("2026-06-21T04:15:00Z").toEpochMilli()
        val pos = SolarBearingCalculator.compute(39.9, 116.3, noonUtc)
        assertTrue("Expected daylight at solar noon, elev=${pos.elevationDegrees}", pos.isDaylight)
        assertEquals("Expected sun roughly due south (180°)", 180f, pos.azimuthDegrees, 8f)
        assertTrue("Summer solstice noon in Beijing should be > 70°", pos.elevationDegrees > 70f)
    }

    @Test
    fun beijingMidnightIsBelowHorizon() {
        val midnightUtc = Instant.parse("2026-12-21T16:15:00Z").toEpochMilli()
        val pos = SolarBearingCalculator.compute(39.9, 116.3, midnightUtc)
        assertFalse("Expected night at midnight", pos.isDaylight)
        assertTrue("Elevation should be well below 0°", pos.elevationDegrees < -30f)
    }

    @Test
    fun azimuthAlwaysNormalized0To360() {
        val t = Instant.parse("2026-03-20T00:00:00Z").toEpochMilli()
        val pos = SolarBearingCalculator.compute(39.9, 116.3, t)
        assertTrue(pos.azimuthDegrees in 0f..360f)
    }
}

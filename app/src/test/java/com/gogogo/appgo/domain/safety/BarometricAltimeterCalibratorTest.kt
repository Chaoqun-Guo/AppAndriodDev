package com.gogogo.appgo.domain.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BarometricAltimeterCalibratorTest {

    @Test
    fun standardSeaLevelMatchesZeroMeters() {
        val alt = BarometricAltimeterCalibrator.altitudeFromPressure(
            pressureHpa = BarometricAltimeterCalibrator.STANDARD_SEA_LEVEL_HPA,
        )
        assertNotNull(alt)
        assertEquals(0.0, alt!!, 0.05)
        assertFalse(BarometricAltimeterCalibrator.isCustomCalibrated(BarometricAltimeterCalibrator.STANDARD_SEA_LEVEL_HPA))
    }

    @Test
    fun calibrationRoundTripsKnownElevations() {
        for (targetAlt in listOf(50.0, 850.0, 2400.0, 3800.0)) {
            val ambientAtHighQnh = 1024.0 * Math.pow(1.0 - 2.25577e-5 * targetAlt, 5.25588)
            val qnh = BarometricAltimeterCalibrator.seaLevelPressureFromKnownAltitude(ambientAtHighQnh, targetAlt)
            assertNotNull(qnh)
            assertEquals(1024.0, qnh!!, 0.1)
            val recovered = BarometricAltimeterCalibrator.altitudeFromPressure(ambientAtHighQnh, qnh)
            assertNotNull(recovered)
            assertEquals(targetAlt, recovered!!, 0.5)
            assertTrue(BarometricAltimeterCalibrator.isCustomCalibrated(qnh))
        }
    }

    @Test
    fun guardsInvalidPressuresAndFormatsQnh() {
        assertNull(BarometricAltimeterCalibrator.altitudeFromPressure(0.0))
        assertNull(BarometricAltimeterCalibrator.altitudeFromPressure(Double.NaN))
        assertNull(BarometricAltimeterCalibrator.seaLevelPressureFromKnownAltitude(-10.0, 500.0))
        assertEquals("1021.5 hPa", BarometricAltimeterCalibrator.formatQnh(1021.5))
    }
}

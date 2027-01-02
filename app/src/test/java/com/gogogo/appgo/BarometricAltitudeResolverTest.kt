package com.gogogo.appgo

import com.gogogo.appgo.domain.safety.AltitudeSourceMode
import com.gogogo.appgo.domain.safety.BarometricAltitudeResolver
import com.gogogo.appgo.domain.safety.BarometricAltimeterCalibrator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BarometricAltitudeResolverTest {

    @Test
    fun resolve_prioritizesManualQnhOverWeatherMslAndGps() {
        val res = BarometricAltitudeResolver.resolve(
            pressureFresh = true,
            pressureHpa = 1000f,
            manualQnhHpa = 1020.0,
            seaLevelPressureHpa = 1013.25f,
            baroOffsetMeters = 50.0,
            trustedGpsAltitudeMeters = 999.0,
        )
        assertEquals(AltitudeSourceMode.BARO_MANUAL, res.mode)
        val expected = BarometricAltimeterCalibrator.altitudeFromPressure(1000.0, 1020.0)
        assertNotNull(expected)
        assertEquals(expected ?: 0.0, res.altitudeMeters ?: 0.0, 0.01)
    }

    @Test
    fun resolve_fallsBackThroughMslBaroGpsAndRaw() {
        val msl = BarometricAltitudeResolver.resolve(
            pressureFresh = true,
            pressureHpa = 1000f,
            manualQnhHpa = null,
            seaLevelPressureHpa = 1015f,
            baroOffsetMeters = 20.0,
            trustedGpsAltitudeMeters = 300.0,
        )
        assertEquals(AltitudeSourceMode.BARO_MSL, msl.mode)

        val baroGps = BarometricAltitudeResolver.resolve(
            pressureFresh = true,
            pressureHpa = 1013.25f,
            manualQnhHpa = null,
            seaLevelPressureHpa = 800f, // out of valid 900..1100 range
            baroOffsetMeters = 123.4,
            trustedGpsAltitudeMeters = 300.0,
        )
        assertEquals(AltitudeSourceMode.BARO_GPS, baroGps.mode)
        assertEquals(123.4, baroGps.altitudeMeters ?: 0.0, 0.5)

        val gpsOnly = BarometricAltitudeResolver.resolve(
            pressureFresh = false,
            pressureHpa = null,
            manualQnhHpa = 1013.25,
            seaLevelPressureHpa = 1013.25f,
            baroOffsetMeters = 10.0,
            trustedGpsAltitudeMeters = 456.7,
        )
        assertEquals(AltitudeSourceMode.GPS, gpsOnly.mode)
        assertEquals(456.7, gpsOnly.altitudeMeters ?: 0.0, 0.001)

        val none = BarometricAltitudeResolver.resolve(
            pressureFresh = false,
            pressureHpa = null,
            manualQnhHpa = null,
            seaLevelPressureHpa = null,
            baroOffsetMeters = null,
            trustedGpsAltitudeMeters = null,
        )
        assertEquals(AltitudeSourceMode.NONE, none.mode)
        assertNull(none.altitudeMeters)
        assertTrue(none.altitudeMeters == null)
    }
}

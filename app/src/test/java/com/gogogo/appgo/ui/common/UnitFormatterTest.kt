package com.gogogo.appgo.ui.common

import com.gogogo.appgo.model.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Test

class UnitFormatterTest {

    @Test
    fun formatsDistanceInMetricAndImperial() {
        assertEquals("500 m", formatDistance(500.0, UnitSystem.METRIC))
        assertEquals("2.50 km", formatDistance(2500.0, UnitSystem.METRIC))
        assertEquals("1.00 mi", formatDistance(1609.344, UnitSystem.IMPERIAL))
        assertEquals("328 ft", formatDistance(100.0, UnitSystem.IMPERIAL))
    }

    @Test
    fun formatsAltitudeTemperatureAndWind() {
        assertEquals("100 m", formatAltitude(100.0, UnitSystem.METRIC))
        assertEquals("328 ft", formatAltitude(100.0, UnitSystem.IMPERIAL))
        assertEquals("0.0°C", formatTemperature(0f, UnitSystem.METRIC))
        assertEquals("32.0°F", formatTemperature(0f, UnitSystem.IMPERIAL))
        assertEquals("10.0 m/s", formatWindSpeed(10f, UnitSystem.METRIC))
        assertEquals("22.4 mph", formatWindSpeed(10f, UnitSystem.IMPERIAL))
    }

    @Test
    fun formatsPaceInMetricAndImperial() {
        assertEquals("--", formatPace(0, UnitSystem.METRIC))
        assertEquals("5'00\"/km", formatPace(300, UnitSystem.METRIC))
        assertEquals("8'03\"/mi", formatPace(300, UnitSystem.IMPERIAL))
    }
}

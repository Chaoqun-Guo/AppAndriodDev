package com.gogogo.appgo.domain.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetGuidanceCalculatorTest {

    @Test
    fun computesDueNorthBearingDistanceAndEta() {
        val target = NavTarget("Summit", 39.91, 116.30)
        val g = TargetGuidanceCalculator.compute(39.90, 116.30, target, speedMps = null)
        assertEquals(0f, g.bearingDeg, 1.0f)
        assertTrue(g.distanceMeters in 1050.0..1150.0)
        // ~1112m at 1.1 m/s ≈ 17 min
        assertTrue(g.etaMinutes!! in 15..19)
    }

    @Test
    fun parsesPlainCoordsAndGeoUris() {
        val p1 = TargetGuidanceCalculator.parseCoordinateOrGeoUri("39.9845, 116.1832", "Camp")
        assertNotNull(p1)
        assertEquals("Camp", p1!!.name)
        assertEquals(39.9845, p1.latitude, 1e-6)
        assertEquals(116.1832, p1.longitude, 1e-6)

        val p2 = TargetGuidanceCalculator.parseCoordinateOrGeoUri("geo:0,0?q=39.95,116.33(Trailhead)")
        assertNotNull(p2)
        assertEquals("Trailhead", p2!!.name)
        assertEquals(39.95, p2.latitude, 1e-6)
        assertEquals(116.33, p2.longitude, 1e-6)

        assertNull(TargetGuidanceCalculator.parseCoordinateOrGeoUri("not a coord"))
        assertNull(TargetGuidanceCalculator.parseCoordinateOrGeoUri("99.0, 200.0"))
    }
}

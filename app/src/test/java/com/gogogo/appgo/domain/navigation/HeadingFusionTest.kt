package com.gogogo.appgo.domain.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class HeadingFusionTest {

    @Test
    fun stationaryUsesCompassAndIgnoresStaleOrSlowGps() {
        assertEquals(120f, HeadingFusion.fuseHeading(120f, 200f, 0.3f, true)!!, 0.01f)
        assertEquals(120f, HeadingFusion.fuseHeading(120f, 200f, 5.0f, false)!!, 0.01f)
        assertNull(HeadingFusion.fuseHeading(null, null, 0f, false))
    }

    @Test
    fun fastMovementPrioritizesGpsBearingWithShortestArcWrap() {
        val fused = HeadingFusion.fuseHeading(compassDeg = 350f, gpsBearingDeg = 10f, gpsSpeedMps = 4.0f, gpsBearingFresh = true)
        assertNotNull(fused)
        // Expected: 350 + (+20 * 0.90) = 368 -> 8 degrees
        assertEquals(8f, fused!!, 0.2f)
    }

    @Test
    fun smoothingHandlesWrapAroundAndSnapsOnLargeTurns() {
        val smoothed = HeadingFusion.smoothHeading(previousDeg = 355f, targetDeg = 5f, alpha = 0.5f)
        assertEquals(0f, smoothed, 0.1f)
        val snapped = HeadingFusion.smoothHeading(previousDeg = 10f, targetDeg = 180f, alpha = 0.45f)
        assertEquals(180f, snapped, 0.01f)
    }
}

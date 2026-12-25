package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.OffRouteDetector
import com.gogogo.appgo.model.GpsTrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OffRouteDetectorTest {

    private fun pt(lat: Double, lon: Double) = GpsTrackPoint(
        latitude = lat,
        longitude = lon,
        altitudeMeters = null,
        timestampMillis = 0L,
        speedMps = null,
    )

    @Test
    fun evaluate_handlesEmptyAndSinglePoint() {
        assertNull(OffRouteDetector.evaluate(31.0, 121.0, emptyList()))

        val single = OffRouteDetector.evaluate(31.0, 121.0, listOf(pt(31.0, 121.0)), thresholdMeters = 20.0)
        assertNotNull(single)
        assertEquals(0.0, single!!.distanceMeters, 0.01)
        assertFalse(single.isOffRoute)
    }

    @Test
    fun evaluate_detectsOnRouteAndOffRouteCorrectly() {
        val route = listOf(
            pt(31.2300, 121.4700),
            pt(31.2300, 121.4800),
            pt(31.2350, 121.4800),
        )

        // Point directly on first segment
        val onRoute = OffRouteDetector.evaluate(31.2300, 121.4750, route, thresholdMeters = 20.0)!!
        assertFalse(onRoute.isOffRoute)
        assertEquals(0, onRoute.nearestSegmentIndex)
        assertTrue(onRoute.distanceMeters < 1.0)

        // Point ~55m north of first segment (0.0005 deg lat ~= 55.27m)
        val offRoute = OffRouteDetector.evaluate(31.2305, 121.4750, route, thresholdMeters = 20.0)!!
        assertTrue(offRoute.isOffRoute)
        assertEquals(0, offRoute.nearestSegmentIndex)
        assertTrue("Expected ~55m, got ${offRoute.distanceMeters}", offRoute.distanceMeters in 50.0..60.0)

        // Point near second vertical segment
        val nearSecond = OffRouteDetector.evaluate(31.2325, 121.4801, route, thresholdMeters = 20.0)!!
        assertEquals(1, nearSecond.nearestSegmentIndex)
        assertFalse(nearSecond.isOffRoute)
    }
}

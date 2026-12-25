package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.RouteProgressCalculator
import com.gogogo.appgo.model.GpsTrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteProgressCalculatorTest {

    @Test
    fun compute_calculatesMidpointProgressRemainingClimbAndEta() {
        // 5 points spaced ~1 km apart northwards, climbing 100m per km
        val pts = (0..4).map { i ->
            GpsTrackPoint(
                latitude = 39.90 + i * 0.009,
                longitude = 116.30,
                altitudeMeters = 100.0 + i * 100.0,
                timestampMillis = i * 600_000L,
                speedMps = 1.5,
            )
        }

        // Standing right at index 2 (midpoint: 50%)
        val mid = RouteProgressCalculator.compute(pts[2].latitude, pts[2].longitude, pts)
        assertNotNull(mid)
        mid!!
        assertEquals(2, mid.closestIndex)
        assertEquals(0.5f, mid.progressFraction, 0.02f)
        assertTrue(mid.remainingDistanceMeters in 1900.0..2100.0)
        assertEquals(200.0, mid.remainingElevationGainMeters, 0.5)
        // ~2km at 5km/h (24m) + 200m at 600m/h (20m) => ~44m (~2640s)
        assertTrue(mid.estimatedRemainingSeconds!! in 2500L..2800L)

        // At finish -> 100%, 0 remaining climb, null ETA
        val end = RouteProgressCalculator.compute(pts[4].latitude, pts[4].longitude, pts)!!
        assertEquals(1.0f, end.progressFraction, 0.001f)
        assertEquals(0.0, end.remainingDistanceMeters, 0.01)
        assertEquals(0.0, end.remainingElevationGainMeters, 0.01)
        assertNull(end.estimatedRemainingSeconds)
    }

    @Test
    fun compute_returnsNullForTooFewPoints() {
        val single = listOf(GpsTrackPoint(39.9, 116.3, 100.0, 0L, 0.0))
        assertNull(RouteProgressCalculator.compute(39.9, 116.3, single))
    }
}

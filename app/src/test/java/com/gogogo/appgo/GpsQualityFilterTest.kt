package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.GpsFilterResult
import com.gogogo.appgo.domain.navigation.GpsQualityFilter
import com.gogogo.appgo.model.GpsTrackPoint
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsQualityFilterTest {

    @Test
    fun evaluate_rejectsLowAccuracySpikeAndStationaryJitter() {
        val prev = GpsTrackPoint(39.9496, 116.3312, 50.0, 1000L, 1.2)

        // Too inaccurate (±80m > 45m)
        val badAcc = GpsTrackPoint(39.9497, 116.3313, 50.0, 5000L, 1.2)
        assertTrue(GpsQualityFilter.evaluate(badAcc, 80f, prev) is GpsFilterResult.Reject)

        // Teleport spike (~1.1 km in 2 seconds -> ~550 m/s)
        val spike = GpsTrackPoint(39.9596, 116.3312, 50.0, 3000L, 1.0)
        assertTrue(GpsQualityFilter.evaluate(spike, 10f, prev) is GpsFilterResult.Reject)

        // Stationary jitter (< 1.5m in 3 seconds)
        val jitter = GpsTrackPoint(39.949605, 116.331205, 50.0, 4000L, 0.1)
        assertTrue(GpsQualityFilter.evaluate(jitter, 8f, prev) is GpsFilterResult.Reject)

        // Valid outdoor step (~11m in 5 seconds)
        val good = GpsTrackPoint(39.9497, 116.3312, 51.0, 6000L, 2.2)
        assertTrue(GpsQualityFilter.evaluate(good, 8f, prev) is GpsFilterResult.Accept)
    }
}

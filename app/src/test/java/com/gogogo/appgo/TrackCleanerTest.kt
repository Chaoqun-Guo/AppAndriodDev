package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.TrackCleaner
import com.gogogo.appgo.model.GpsTrackPoint
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackCleanerTest {

    @Test
    fun removesImpossibleSpikeAndDuplicateWhileKeepingEndpoints() {
        val t = 1_798_000_000_000L
        val pts = listOf(
            GpsTrackPoint(39.9000, 116.3000, 50.0, t, 1.5),
            GpsTrackPoint(39.9000, 116.3000, 50.0, t + 1_000L, 0.0), // duplicate
            GpsTrackPoint(39.9500, 116.3500, 50.0, t + 2_000L, 50.0), // ~7km jump in 1s -> spike!
            GpsTrackPoint(39.9002, 116.3000, 51.0, t + 15_000L, 1.5), // valid
            GpsTrackPoint(39.9004, 116.3000, 52.0, t + 30_000L, 1.5), // end
        )
        val res = TrackCleaner.clean(pts)
        assertEquals(3, res.cleanedPoints.size)
        assertEquals(1, res.removedSpikes)
        assertEquals(1, res.removedDuplicates)
        assertEquals(pts.first(), res.cleanedPoints.first())
        assertEquals(pts.last(), res.cleanedPoints.last())
    }
}

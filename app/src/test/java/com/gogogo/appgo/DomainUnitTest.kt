package com.gogogo.appgo

import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.model.DetailReplayDirection
import com.gogogo.appgo.model.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainUnitTest {

    @Test
    fun replayDomain_haversineAndBuildReplayPoints() {
        val dist = ReplayDomain.haversineMeters(31.2304, 121.4737, 31.2304, 121.4837)
        assertTrue("Expected ~950m, got $dist", dist in 900.0..1000.0)

        val points = listOf(
            TrackPoint(1, 1000L, 31.2304, 121.4737, 10.0, 110, 1.0),
            TrackPoint(1, 2000L, 31.2304, 121.4837, 20.0, 120, 2.0),
        )
        val replay = ReplayDomain.buildReplayPoints(points)
        assertEquals(2, replay.size)
        assertEquals(0.0, replay[0].cumulativeDistanceMeters, 1e-6)
        assertEquals(dist, replay[1].cumulativeDistanceMeters, 1e-3)
        assertEquals(1, ReplayDomain.nextIndex(0, 1, DetailReplayDirection.FORWARD, isLongTrack = false))
        assertEquals(0, ReplayDomain.nextIndex(1, 1, DetailReplayDirection.REVERSE, isLongTrack = false))
    }
}

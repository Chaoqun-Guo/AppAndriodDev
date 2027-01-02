package com.gogogo.appgo.domain.replay

import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.WaypointCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackSplitterTest {

    private fun pt(i: Int) = GpsTrackPoint(
        latitude = 39.9 + i * 0.001,
        longitude = 116.3,
        altitudeMeters = 100.0 + i * 10.0,
        timestampMillis = 1_000L + i * 60_000L,
        speedMps = 1.5,
    )

    @Test
    fun splitsPointsAndWaypointsCleanlyWithoutGaps() {
        assertNull(TrackSplitter.splitAt(listOf(pt(0), pt(1), pt(2)), emptyList(), 1))

        val pts = (0..5).map(::pt)
        val wpts = listOf(
            GpsWaypoint("Start Water", WaypointCategory.WATER, "", 39.901, 116.3, 110.0, 61_000L),
            GpsWaypoint("Summit", WaypointCategory.VIEW, "", 39.905, 116.3, 150.0, 301_000L),
        )
        val result = TrackSplitter.splitAt(pts, wpts, splitIndex = 3)
        assertNotNull(result)
        assertEquals(3, result!!.splitIndex)
        assertEquals(4, result.first.points.size)
        assertEquals(3, result.second.points.size)
        // Shared boundary point prevents gap
        assertEquals(result.first.points.last(), result.second.points.first())
        assertEquals(listOf("Start Water"), result.first.waypoints.map { it.name })
        assertEquals(listOf("Summit"), result.second.waypoints.map { it.name })
        assertTrue(result.first.distanceMeters > 0.0)
        assertTrue(result.second.distanceMeters > 0.0)
        assertEquals(180L, result.first.durationSeconds)
        assertEquals(120L, result.second.durationSeconds)
        assertEquals(30.0, result.first.elevationGainMeters, 1e-6)
        assertEquals(20.0, result.second.elevationGainMeters, 1e-6)
    }
}

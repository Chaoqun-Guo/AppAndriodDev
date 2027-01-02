package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.CheckpointKind
import com.gogogo.appgo.domain.navigation.RouteCheckpointPlanner
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.WaypointCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class RouteCheckpointPlannerTest {

    @Test
    fun buildCheckpoints_ordersStopsComputesEtasAndFlagsAfterSunset() {
        val pts = listOf(
            GpsTrackPoint(39.9000, 116.3000, 100.0, 1000L, null),
            GpsTrackPoint(39.9100, 116.3000, 350.0, 2000L, null), // ~1.1km, +250m
            GpsTrackPoint(39.9200, 116.3000, 620.0, 3000L, null), // ~2.2km, peak
            GpsTrackPoint(39.9350, 116.3000, 200.0, 4000L, null), // ~3.9km, finish
        )
        val wpt = GpsWaypoint(
            name = "半山泉",
            category = WaypointCategory.WATER,
            note = "",
            latitude = 39.9101,
            longitude = 116.3000,
            altitudeMeters = 350.0,
            timestampMillis = 2000L,
        )
        val list = RouteCheckpointPlanner.buildCheckpoints(
            points = pts,
            waypoints = listOf(wpt),
            startTime = LocalTime.of(16, 0),
            sunsetTimeText = "17:00",
        )
        assertEquals(4, list.size)
        assertEquals(CheckpointKind.START, list[0].kind)
        assertEquals("16:00", list[0].etaClockHHmm)
        assertFalse(list[0].isAfterSunset)

        assertEquals(CheckpointKind.WAYPOINT, list[1].kind)
        assertEquals("半山泉", list[1].label)
        assertTrue(list[1].segmentGainMeters > 200.0)

        assertEquals(CheckpointKind.HIGHEST_POINT, list[2].kind)
        assertEquals(2, list[2].pointIndex)

        assertEquals(CheckpointKind.END, list[3].kind)
        assertTrue(list[3].isAfterSunset)
        assertTrue(list[3].cumulativeSeconds > 3600L)
    }

    @Test
    fun buildCheckpoints_returnsEmptyForSinglePoint() {
        val single = listOf(GpsTrackPoint(39.9, 116.3, 100.0, 1000L, null))
        assertTrue(RouteCheckpointPlanner.buildCheckpoints(single).isEmpty())
    }
}

package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.RouteManeuverExtractor
import com.gogogo.appgo.domain.navigation.TurnType
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.WaypointCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteManeuverExtractorTest {

    @Test
    fun extract_detectsRightTurnAndFusesWaypoint() {
        // Walk north ~120m then turn east ~120m (90° right turn)
        val pts = listOf(
            GpsTrackPoint(39.9500, 116.3000, 50.0, 1000L, 1.2),
            GpsTrackPoint(39.9503, 116.3000, 50.0, 2000L, 1.2),
            GpsTrackPoint(39.9506, 116.3000, 50.0, 3000L, 1.2),
            GpsTrackPoint(39.9509, 116.3000, 50.0, 4000L, 1.2),
            GpsTrackPoint(39.9509, 116.3004, 50.0, 5000L, 1.2),
            GpsTrackPoint(39.9509, 116.3008, 50.0, 6000L, 1.2),
            GpsTrackPoint(39.9509, 116.3012, 50.0, 7000L, 1.2),
        )
        val wpts = listOf(
            GpsWaypoint("山泉水源", WaypointCategory.WATER, "补水", 39.9506, 116.30005, 50.0, 3000L),
        )
        val maneuvers = RouteManeuverExtractor.extract(pts, wpts)
        assertEquals(TurnType.DEPART, maneuvers.first().type)
        assertEquals(TurnType.ARRIVE, maneuvers.last().type)
        assertTrue(maneuvers.any { it.type == TurnType.TURN_RIGHT })
        assertTrue(maneuvers.any { it.type == TurnType.WAYPOINT && it.instruction.contains("山泉水源") })
    }

    @Test
    fun extract_skipsFakeTurnAcrossSegmentBreak() {
        val pts = listOf(
            GpsTrackPoint(39.9500, 116.3000, 50.0, 1000L, 1.2),
            GpsTrackPoint(39.9504, 116.3000, 50.0, 2000L, 1.2),
            GpsTrackPoint(39.9508, 116.3000, 50.0, 3000L, 1.2),
            GpsTrackPoint(39.9700, 116.3200, 50.0, 900000L, 1.2),
            GpsTrackPoint(39.9700, 116.3205, 50.0, 901000L, 1.2),
            GpsTrackPoint(39.9700, 116.3210, 50.0, 902000L, 1.2),
        )
        val maneuvers = RouteManeuverExtractor.extract(pts, segmentBreakIndices = setOf(3))
        assertTrue(maneuvers.none { it.type == TurnType.TURN_RIGHT || it.type == TurnType.TURN_LEFT })
    }
}

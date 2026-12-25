package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.TrackEditor
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.WaypointCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackEditorTest {

    @Test
    fun trim_slicesPointsAndFiltersWaypointsByTime() {
        val pts = (0..10).map { i ->
            GpsTrackPoint(39.9 + i * 0.001, 116.3, 100.0 + i, 1000L + i * 100_000L, 1.5)
        }
        val wpts = listOf(
            GpsWaypoint("起点", WaypointCategory.VIEW, "", 39.9, 116.3, 100.0, 1000L),
            GpsWaypoint("中段水源", WaypointCategory.WATER, "", 39.905, 116.3, 105.0, 501_000L),
            GpsWaypoint("终点", WaypointCategory.CAMP, "", 39.910, 116.3, 110.0, 1_001_000L),
        )

        val trimmed = TrackEditor.trim(pts, wpts, 0.3f, 0.7f)
        assertEquals(5, trimmed.points.size) // indices 3..7
        assertEquals(1, trimmed.waypoints.size)
        assertEquals("中段水源", trimmed.waypoints[0].name)
    }

    @Test
    fun merge_ordersChronologicallyAndDeduplicatesWaypoints() {
        val day2Pts = listOf(
            GpsTrackPoint(39.92, 116.32, 200.0, 2_000_000L, 1.0),
            GpsTrackPoint(39.93, 116.33, 210.0, 2_100_000L, 1.0),
        )
        val day1Pts = listOf(
            GpsTrackPoint(39.90, 116.30, 100.0, 1_000_000L, 1.0),
            GpsTrackPoint(39.91, 116.31, 150.0, 1_100_000L, 1.0),
        )
        val sharedCamp = GpsWaypoint("山顶营地", WaypointCategory.CAMP, "", 39.915, 116.315, 180.0, 1_500_000L)

        val merged = TrackEditor.merge(
            listOf(
                day2Pts to listOf(sharedCamp),
                day1Pts to listOf(sharedCamp),
            )
        )
        assertEquals(4, merged.points.size)
        assertEquals(1_000_000L, merged.points.first().timestampMillis)
        assertEquals(2_100_000L, merged.points.last().timestampMillis)
        assertEquals(1, merged.waypoints.size)
    }
}

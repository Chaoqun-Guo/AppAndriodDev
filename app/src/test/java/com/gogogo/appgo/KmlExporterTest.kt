package com.gogogo.appgo

import com.gogogo.appgo.data.GpxParser
import com.gogogo.appgo.data.KmlExporter
import com.gogogo.appgo.data.TrackImportParser
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.WaypointCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class KmlExporterTest {

    @Test
    fun exportsValidKmlRoundTripWithTrackAndWaypoint() {
        val detail = GpxParser.buildDetail(
            fileName = "ridge.gpx",
            trackName = "Ridge & Peak",
            points = listOf(
                GpsTrackPoint(39.95, 116.18, 200.0, 1_798_000_000_000L, 1.5),
                GpsTrackPoint(39.96, 116.19, 350.0, 1_798_000_600_000L, 1.5),
            ),
            waypoints = listOf(
                GpsWaypoint("泉水", WaypointCategory.WATER, "可补给", 39.955, 116.185, 260.0, 1_798_000_300_000L),
            ),
        )
        val kml = KmlExporter.toKml(detail)
        assertTrue(kml.contains("<kml "))
        assertTrue(kml.contains("Ridge &amp; Peak"))
        assertTrue(kml.contains("<LineString>"))
        assertTrue(kml.contains("116.1800000,39.9500000,200.00"))
        assertTrue(kml.contains("<Point><coordinates>116.1850000,39.9550000,260.00</coordinates></Point>"))

        // Round-trip back via our own KML importer
        val reimported = TrackImportParser.parseToCanonicalGpx(
            suggestedName = "ridge.kml",
            rawBytes = kml.toByteArray(StandardCharsets.UTF_8),
        ).getOrThrow()
        assertEquals(2, reimported.pointCount)
        assertEquals(1, reimported.waypointCount)
    }
}

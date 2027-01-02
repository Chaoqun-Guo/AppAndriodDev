package com.gogogo.appgo

import com.gogogo.appgo.data.FavoritePlaceCategory
import com.gogogo.appgo.data.TrackImportFormat
import com.gogogo.appgo.data.WaypointPackImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaypointPackImporterTest {

    @Test
    fun parseWaypoints_extractsGpxWaypointsAndMapsCategories() {
        val gpx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="AppGoTest">
              <wpt lat="39.992" lon="116.185"><name>香炉峰顶</name><sym>Summit</sym></wpt>
              <wpt lat="39.998" lon="116.205"><name>樱桃沟泉水</name><sym>Water Source</sym></wpt>
              <wpt lat="40.010" lon="116.220"><name>鞍部营地</name><sym>Campground</sym></wpt>
            </gpx>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val (format, items) = WaypointPackImporter.parseWaypoints("peaks.gpx", gpx).getOrThrow()
        assertEquals(TrackImportFormat.GPX, format)
        assertEquals(3, items.size)
        assertEquals(FavoritePlaceCategory.PEAK, items[0].category)
        assertEquals(FavoritePlaceCategory.WATER, items[1].category)
        assertEquals(FavoritePlaceCategory.CAMP, items[2].category)
    }

    @Test
    fun parseWaypoints_extractsGeoJsonPointsAndRejectsEmpty() {
        val geoJson = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "properties": {"name": "Trailhead Parking"},
                  "geometry": {"type": "Point", "coordinates": [116.20, 39.98, 120]}
                }
              ]
            }
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val (format, items) = WaypointPackImporter.parseWaypoints("poi.geojson", geoJson).getOrThrow()
        assertEquals(TrackImportFormat.GEOJSON, format)
        assertEquals(1, items.size)
        assertEquals("Trailhead Parking", items[0].name)
        assertEquals(FavoritePlaceCategory.PARKING, items[0].category)

        assertTrue(WaypointPackImporter.parseWaypoints("empty.gpx", ByteArray(0)).isFailure)
    }

    @Test
    fun exportToGpx_roundTripsAndEscapesXmlAndConvertsGcj02() {
        val gpxIn = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="Test">
              <wpt lat="39.992" lon="116.185"><name>Peak &amp; View</name><sym>Summit</sym></wpt>
            </gpx>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val (_, wgs) = WaypointPackImporter.parseWaypoints("raw.gpx", gpxIn, convertGcj02ToWgs84 = false).getOrThrow()
        val (_, converted) = WaypointPackImporter.parseWaypoints("raw.gpx", gpxIn, convertGcj02ToWgs84 = true).getOrThrow()
        // GCJ-02 -> WGS-84 in Beijing shifts coordinates noticeably
        assertTrue(kotlin.math.abs(wgs[0].longitude - converted[0].longitude) > 0.002)

        val exported = WaypointPackImporter.exportToGpx(
            listOf(
                com.gogogo.appgo.domain.navigation.OfflinePoiItem(
                    id = "1",
                    name = "Peak & <Camp>",
                    latitude = 39.992,
                    longitude = 116.185,
                    elevationMeters = 557.0,
                    category = com.gogogo.appgo.domain.navigation.OfflinePoiCategory.PEAK,
                    source = com.gogogo.appgo.domain.navigation.OfflinePoiSource.FAVORITE,
                )
            )
        )
        assertTrue(exported.contains("Peak &amp; &lt;Camp&gt;"))
        val (fmt, reimported) = WaypointPackImporter.parseWaypoints("out.gpx", exported.toByteArray(Charsets.UTF_8)).getOrThrow()
        assertEquals(TrackImportFormat.GPX, fmt)
        assertEquals(1, reimported.size)
        assertEquals(FavoritePlaceCategory.PEAK, reimported[0].category)
    }
}

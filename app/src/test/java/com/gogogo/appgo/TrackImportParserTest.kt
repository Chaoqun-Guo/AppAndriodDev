package com.gogogo.appgo

import com.gogogo.appgo.data.GpxParser
import com.gogogo.appgo.data.TrackImportFormat
import com.gogogo.appgo.data.TrackImportParser
import com.gogogo.appgo.domain.navigation.CoordTransform
import com.gogogo.appgo.domain.replay.ReplayDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

class TrackImportParserTest {

    @Test
    fun parsesKmlLineStringAndPointToGpx() {
        val kml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <kml xmlns="http://www.opengis.net/kml/2.2">
              <Document>
                <name>Fragrant Hills Loop</name>
                <Placemark>
                  <name>Main Track</name>
                  <LineString>
                    <coordinates>
                      116.1850,39.9920,120.5 116.1860,39.9930,135.2 116.1870,39.9940,150.0
                    </coordinates>
                  </LineString>
                </Placemark>
                <Placemark>
                  <name>Summit</name>
                  <description>Viewpoint</description>
                  <Point>
                    <coordinates>116.1870,39.9940,150.0</coordinates>
                  </Point>
                </Placemark>
              </Document>
            </kml>
        """.trimIndent()

        val result = TrackImportParser.parseToCanonicalGpx(
            suggestedName = "hills.kml",
            rawBytes = kml.toByteArray(StandardCharsets.UTF_8),
            convertGcj02ToWgs84 = false,
        ).getOrThrow()

        assertEquals(TrackImportFormat.KML, result.format)
        assertEquals(3, result.pointCount)
        assertEquals(1, result.waypointCount)
        assertEquals("hills", result.baseName)

        val detail = GpxParser.parse("hills.gpx", ByteArrayInputStream(result.gpxBytes))
        assertEquals("Fragrant Hills Loop", detail.trackName)
        assertEquals(3, detail.points.size)
        assertEquals(39.9920, detail.points.first().latitude, 1e-5)
        assertEquals(116.1850, detail.points.first().longitude, 1e-5)
        assertEquals(1, detail.waypoints.size)
        assertEquals("Summit", detail.waypoints.first().name)
    }

    @Test
    fun parsesGeoJsonWithGcj02Conversion() {
        val wgsLat = 39.9087
        val wgsLon = 116.3975
        val (gcjLat, gcjLon) = CoordTransform.wgs84ToGcj02(wgsLat, wgsLon)
        val geoJson = """
            {
              "type": "FeatureCollection",
              "name": "City Walk",
              "features": [
                {
                  "type": "Feature",
                  "properties": { "name": "Route" },
                  "geometry": {
                    "type": "LineString",
                    "coordinates": [
                      [$gcjLon, $gcjLat, 50.0],
                      [${gcjLon + 0.001}, ${gcjLat + 0.001}, 52.0]
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val result = TrackImportParser.parseToCanonicalGpx(
            suggestedName = "walk.geojson",
            rawBytes = geoJson.toByteArray(StandardCharsets.UTF_8),
            convertGcj02ToWgs84 = true,
        ).getOrThrow()

        assertEquals(TrackImportFormat.GEOJSON, result.format)
        assertTrue(result.convertedFromGcj02)
        assertEquals("walk_wgs84", result.baseName)

        val detail = GpxParser.parse("walk_wgs84.gpx", ByteArrayInputStream(result.gpxBytes))
        val errMeters = ReplayDomain.haversineMeters(
            wgsLat,
            wgsLon,
            detail.points.first().latitude,
            detail.points.first().longitude,
        )
        assertTrue("Expected converted point within 1m of WGS-84 origin, got $errMeters", errMeters < 1.0)
    }

    @Test
    fun parsesKmlGxTrackWithTimestamps() {
        val kml = """
            <kml xmlns="http://www.opengis.net/kml/2.2" xmlns:gx="http://www.google.com/kml/ext/2.2">
              <Document>
                <Placemark>
                  <gx:Track>
                    <when>2026-12-25T02:00:00Z</when>
                    <when>2026-12-25T02:01:00Z</when>
                    <gx:coord>116.3000 39.9500 100</gx:coord>
                    <gx:coord>116.3010 39.9510 105</gx:coord>
                  </gx:Track>
                </Placemark>
              </Document>
            </kml>
        """.trimIndent()

        val result = TrackImportParser.parseToCanonicalGpx(
            suggestedName = "gx.kml",
            rawBytes = kml.toByteArray(StandardCharsets.UTF_8),
        ).getOrThrow()

        assertEquals(2, result.pointCount)
        val detail = GpxParser.parse("gx.gpx", ByteArrayInputStream(result.gpxBytes))
        assertEquals(60L, detail.durationSeconds)
        assertEquals(105.0, detail.points[1].altitudeMeters ?: 0.0, 0.1)
    }
}

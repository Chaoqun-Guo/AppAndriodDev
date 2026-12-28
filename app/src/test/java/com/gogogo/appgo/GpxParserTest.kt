package com.gogogo.appgo

import com.gogogo.appgo.data.GpxParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

class GpxParserTest {

    @Test
    fun parse_readsPointsExtensionsAndComputesMetrics() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="AppGo" xmlns="http://www.topografix.com/GPX/1/1">
              <trk>
                <name>晨跑测试</name>
                <trkseg>
                  <trkpt lat="31.2304000" lon="121.4737000">
                    <ele>10.00</ele>
                    <time>2026-12-25T01:00:00Z</time>
                    <extensions><speed>2.50</speed><pressure_hpa>1013.20</pressure_hpa><hr>148</hr></extensions>
                  </trkpt>
                  <trkpt lat="31.2304000" lon="121.4837000">
                    <ele>35.00</ele>
                    <time>2026-12-25T01:05:00Z</time>
                    <extensions><speed>3.50</speed></extensions>
                  </trkpt>
                  <trkpt lat="31.2304000" lon="121.4837000">
                    <ele>25.00</ele>
                    <time>2026-12-25T01:10:00Z</time>
                  </trkpt>
                </trkseg>
              </trk>
            </gpx>
        """.trimIndent()

        val detail = GpxParser.parse("run.gpx", ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)))
        assertEquals("晨跑测试", detail.trackName)
        assertEquals(3, detail.points.size)
        assertEquals(600L, detail.durationSeconds)
        assertTrue("Expected ~950m, got ${detail.totalDistanceMeters}", detail.totalDistanceMeters in 900.0..1000.0)
        assertEquals(25.0, detail.elevationGainMeters, 0.01)
        assertEquals(10.0, detail.elevationLossMeters, 0.01)
        assertEquals(10.0, detail.minElevationMeters!!, 0.01)
        assertEquals(35.0, detail.maxElevationMeters!!, 0.01)
        assertEquals(3.5, detail.maxSpeedMps!!, 0.01)
        assertNotNull(detail.averageSpeedMps)
        assertNotNull(detail.averagePaceSecondsPerKm)
        assertEquals(1013.2f, detail.points[0].pressureHpa!!, 0.05f)
        assertEquals(148, detail.points[0].heartRateBpm)
    }

    @Test
    fun parse_handlesEmptyTrackSafely() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?><gpx version="1.1"><trk><trkseg></trkseg></trk></gpx>"""
        val detail = GpxParser.parse("empty.gpx", ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)))
        assertEquals(0, detail.points.size)
        assertEquals(0.0, detail.totalDistanceMeters, 1e-6)
        assertEquals(0L, detail.durationSeconds)
        assertEquals("empty", detail.trackName)
    }

    @Test
    fun peekFirstCoordinate_readsFirstPointQuickly() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1"><trk><trkseg>
              <trkpt lat="31.2304160" lon="121.4737010"><ele>10</ele></trkpt>
              <trkpt lat="32.0000000" lon="122.0000000"><ele>20</ele></trkpt>
            </trkseg></trk></gpx>
        """.trimIndent()
        val first = GpxParser.peekFirstCoordinate(ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)))
        assertNotNull(first)
        assertEquals(31.230416, first!!.first, 1e-6)
        assertEquals(121.473701, first.second, 1e-6)

        val empty = GpxParser.peekFirstCoordinate(ByteArrayInputStream("<gpx></gpx>".toByteArray(StandardCharsets.UTF_8)))
        assertEquals(null, empty)
    }

    @Test
    fun parse_readsWaypointsAndSmoothsMinorElevationNoise() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1">
              <wpt lat="39.9501" lon="116.3321">
                <ele>82.5</ele>
                <time>2026-12-25T02:00:00Z</time>
                <name>山泉补给</name>
                <desc>水质清澈</desc>
                <sym>Water Source</sym>
              </wpt>
              <trk><trkseg>
                <trkpt lat="39.9500" lon="116.3320"><ele>100.0</ele><time>2026-12-25T02:00:00Z</time></trkpt>
                <trkpt lat="39.9501" lon="116.3320"><ele>100.8</ele><time>2026-12-25T02:00:10Z</time></trkpt>
                <trkpt lat="39.9502" lon="116.3320"><ele>100.2</ele><time>2026-12-25T02:00:20Z</time></trkpt>
                <trkpt lat="39.9503" lon="116.3320"><ele>105.0</ele><time>2026-12-25T02:00:30Z</time></trkpt>
              </trkseg></trk>
            </gpx>
        """.trimIndent()

        val detail = GpxParser.parse("wpt.gpx", ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)))
        assertEquals(1, detail.waypoints.size)
        assertEquals("山泉补给", detail.waypoints[0].name)
        assertEquals("水源", detail.waypoints[0].category.label)
        assertEquals("水质清澈", detail.waypoints[0].note)
        // Only the real 100.0 -> 105.0 climb counts (0.8m jitter ignored)
        assertEquals(5.0, detail.elevationGainMeters, 0.01)
        assertEquals(0.0, detail.elevationLossMeters, 0.01)
    }

    @Test
    fun parse_skipsDistanceAndElevationAcrossMultipleTrksegs() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1">
              <trk>
                <name>分段测试</name>
                <trkseg>
                  <trkpt lat="39.9500" lon="116.3000"><ele>50.0</ele><time>2026-12-28T05:00:00Z</time></trkpt>
                  <trkpt lat="39.9509" lon="116.3000"><ele>60.0</ele><time>2026-12-28T05:01:00Z</time></trkpt>
                </trkseg>
                <trkseg>
                  <trkpt lat="39.9700" lon="116.3000"><ele>90.0</ele><time>2026-12-28T08:30:00Z</time></trkpt>
                  <trkpt lat="39.9709" lon="116.3000"><ele>95.0</ele><time>2026-12-28T08:31:00Z</time></trkpt>
                </trkseg>
              </trk>
            </gpx>
        """.trimIndent()

        val detail = GpxParser.parse("multi.gpx", ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)))
        assertEquals(4, detail.points.size)
        // Two ~100m segments only — the 2.1km gap between segments must NOT be bridged
        assertTrue("Expected ~200m, got ${detail.totalDistanceMeters}", detail.totalDistanceMeters in 180.0..220.0)
        // Elevation climb is +10m in seg1 and +5m in seg2 (no phantom +30m bridge between 60m and 90m)
        assertEquals(15.0, detail.elevationGainMeters, 0.01)
        assertEquals(setOf(2), detail.segmentBreakIndices)
    }

    @Test
    fun parse_ignoresMultiMinuteGapTeleportInsideSingleTrkseg() {
        // Mirrors real S23 track 20261228_徒步.gpx pt 217 -> pt 218 (3.5h gap, ~2.09km straight jump)
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1">
              <trk>
                <trkseg>
                  <trkpt lat="39.9500" lon="116.3000"><ele>50.0</ele><time>2026-12-28T05:18:00Z</time></trkpt>
                  <trkpt lat="39.9509" lon="116.3000"><ele>52.0</ele><time>2026-12-28T05:19:00Z</time></trkpt>
                  <trkpt lat="39.9698" lon="116.3000"><ele>54.0</ele><time>2026-12-28T08:49:30Z</time></trkpt>
                </trkseg>
              </trk>
            </gpx>
        """.trimIndent()

        val detail = GpxParser.parse("gap.gpx", ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)))
        assertTrue("Expected only ~100m, got ${detail.totalDistanceMeters}", detail.totalDistanceMeters in 90.0..115.0)
        assertTrue("Max speed should stay normal, got ${detail.maxSpeedMps}", (detail.maxSpeedMps ?: 0.0) <= 5.0)
        assertEquals(setOf(2), detail.segmentBreakIndices)
    }
}

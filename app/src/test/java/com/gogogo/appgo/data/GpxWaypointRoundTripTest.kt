package com.gogogo.appgo.data

import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.WaypointCategory
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GpxWaypointRoundTripTest {

    @Test
    fun waypointXmlRoundTripPreservesMetadataAcrossEditAndDelete() {
        val original = GpsWaypoint(
            name = "水源地A",
            latitude = 39.9876543,
            longitude = 116.1234567,
            altitudeMeters = 456.78,
            timestampMillis = 1766700000000L,
            category = WaypointCategory.WATER,
            note = "山泉水量充足",
            photoFileName = "wpt_1766700000000.jpg",
        )
        val xml1 = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?>""")
            append("""<gpx version="1.1" creator="AppGo">""")
            append(GpsLogRepository.buildWaypointXml(original))
            append("</gpx>")
        }
        val parsed1 = GpxParser.parse("test.gpx", ByteArrayInputStream(xml1.toByteArray(Charsets.UTF_8)))
        assertEquals(1, parsed1.waypoints.size)
        val w1 = parsed1.waypoints[0]
        assertEquals("水源地A", w1.name)
        assertEquals(WaypointCategory.WATER, w1.category)
        assertEquals("山泉水量充足", w1.note)
        assertEquals("wpt_1766700000000.jpg", w1.photoFileName)
        assertEquals(456.78, w1.altitudeMeters ?: 0.0, 0.01)

        // Simulate editing name/category/note while preserving photo, altitude, and timestamp.
        val edited = w1.copy(
            name = "营地B",
            category = WaypointCategory.CAMP,
            note = "避风平地可扎3顶账",
        )
        val xml2 = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?>""")
            append("""<gpx version="1.1" creator="AppGo">""")
            append(GpsLogRepository.buildWaypointXml(edited))
            append("</gpx>")
        }
        val parsed2 = GpxParser.parse("test.gpx", ByteArrayInputStream(xml2.toByteArray(Charsets.UTF_8)))
        assertEquals(1, parsed2.waypoints.size)
        val w2 = parsed2.waypoints[0]
        assertEquals("营地B", w2.name)
        assertEquals(WaypointCategory.CAMP, w2.category)
        assertEquals("避风平地可扎3顶账", w2.note)
        assertEquals("wpt_1766700000000.jpg", w2.photoFileName)
        assertEquals(456.78, w2.altitudeMeters ?: 0.0, 0.01)
        assertEquals(1766700000000L, w2.timestampMillis)

        // Verify optional fields stay clean when blank/null.
        val minimal = GpsWaypoint(
            name = "岔路",
            latitude = 40.0,
            longitude = 116.0,
            altitudeMeters = null,
            timestampMillis = 1766700000000L,
            category = WaypointCategory.JUNCTION,
            note = "",
            photoFileName = null,
        )
        val xml3 = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?>""")
            append("""<gpx version="1.1" creator="AppGo">""")
            append(GpsLogRepository.buildWaypointXml(minimal))
            append("</gpx>")
        }
        val parsed3 = GpxParser.parse("test.gpx", ByteArrayInputStream(xml3.toByteArray(Charsets.UTF_8)))
        assertEquals(1, parsed3.waypoints.size)
        assertNull(parsed3.waypoints[0].photoFileName)
        assertEquals("", parsed3.waypoints[0].note)
    }
}

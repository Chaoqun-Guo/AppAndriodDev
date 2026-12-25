package com.gogogo.appgo

import com.gogogo.appgo.domain.safety.SosHelper
import com.gogogo.appgo.domain.safety.SosPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyHelpersTest {

    @Test
    fun formatSosMessage_includesCoordinatesOsmLinkAndOfflineNotice() {
        val msg = SosHelper.formatSosMessage(
            SosPayload(
                latitude = 39.949624,
                longitude = 116.331192,
                altitudeMeters = 80.4,
                accuracyMeters = 12f,
                addressText = "中国 北京市 海淀区",
                isRecording = true,
                fileName = "香山徒步.gpx",
                offRouteDistanceMeters = 45.2,
                isOffline = true,
                timestampMillis = 1_798_160_000_000L,
            )
        )
        assertTrue(msg.contains("39.949624, 116.331192"))
        assertTrue(msg.contains("https://www.openstreetmap.org/?mlat=39.949624&mlon=116.331192"))
        assertTrue(msg.contains("80 m"))
        assertTrue(msg.contains("±12 m"))
        assertTrue(msg.contains("香山徒步.gpx"))
        assertTrue(msg.contains("当前无互联网"))
    }

    @Test
    fun bearingAndTrackBackGuidance_pointInExpectedDirection() {
        // Due north should be ~0 degrees
        val north = SosHelper.bearingDegrees(39.0, 116.0, 40.0, 116.0)
        assertTrue("Expected ~0°, got $north", north < 1f || north > 359f)

        // Due east should be ~90 degrees
        val east = SosHelper.bearingDegrees(39.0, 116.0, 39.0, 117.0)
        assertEquals(90f, east, 1f)

        val guidance = SosHelper.computeTrackBackGuidance(39.0, 116.0, 39.0, 116.01, pointCount = 12)
        assertTrue("Expected ~860m, got ${guidance.distanceToStartMeters}", guidance.distanceToStartMeters in 800.0..950.0)
        assertEquals(90f, guidance.bearingToStartDegrees, 1f)
        assertEquals(12, guidance.pointCount)
    }
}

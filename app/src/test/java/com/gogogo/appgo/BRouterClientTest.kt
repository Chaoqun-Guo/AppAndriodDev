package com.gogogo.appgo

import com.gogogo.appgo.data.BRouterClient
import com.gogogo.appgo.data.BRouterProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BRouterClientTest {

    @Test
    fun buildRequestUrl_formatsLonLatOrderAndProfile() {
        val url = BRouterClient.buildRequestUrl(
            waypoints = listOf(39.95 to 116.30, 39.98 to 116.20),
            profile = BRouterProfile.HIKING_MOUNTAIN,
        )
        assertTrue(url.contains("lonlats=116.300000,39.950000|116.200000,39.980000"))
        assertTrue(url.contains("profile=hiking-mountain"))
        assertTrue(url.contains("format=geojson"))
    }

    @Test
    fun parseGeoJsonTrackPoints_parsesElevationAndHandlesInvalidJson() {
        val json = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "geometry": {
                    "type": "LineString",
                    "coordinates": [
                      [116.3000, 39.9500, 52.5],
                      [116.3050, 39.9550, 88.0],
                      [116.3100, 39.9600]
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val pts = BRouterClient.parseGeoJsonTrackPoints(json)
        assertEquals(3, pts.size)
        assertEquals(39.95, pts[0].latitude, 1e-6)
        assertEquals(116.30, pts[0].longitude, 1e-6)
        assertEquals(52.5, pts[0].altitudeMeters!!, 1e-6)
        assertEquals(null, pts[2].altitudeMeters)
        assertTrue(BRouterClient.parseGeoJsonTrackPoints("not-json").isEmpty())
    }

    @Test
    fun normalizeBaseUrl_validatesSecurityAndNormalizesTrailingSlash() {
        assertEquals(
            "https://routing.example.org/brouter",
            BRouterClient.normalizeBaseUrl("  https://routing.example.org/brouter///  ").getOrThrow(),
        )
        assertEquals(
            "http://127.0.0.1:17777/brouter",
            BRouterClient.normalizeBaseUrl("http://127.0.0.1:17777/brouter/").getOrThrow(),
        )
        assertTrue(BRouterClient.normalizeBaseUrl("http://remote.example.org/brouter").isFailure)
        assertTrue(BRouterClient.normalizeBaseUrl("https://user:pass@routing.example.org/brouter").isFailure)
        assertTrue(BRouterClient.normalizeBaseUrl("https://routing.example.org/brouter?foo=1").isFailure)
        assertTrue(BRouterClient.normalizeBaseUrl("https://routing.example.org/brouter#frag").isFailure)
        assertTrue(BRouterClient.normalizeBaseUrl("   ").isFailure)

        val custom = BRouterClient.buildRequestUrl(
            waypoints = listOf(39.9 to 116.3, 40.0 to 116.4),
            baseUrl = "https://mirror.example.org/brouter",
        )
        assertTrue(custom.startsWith("https://mirror.example.org/brouter?lonlats="))
    }
}

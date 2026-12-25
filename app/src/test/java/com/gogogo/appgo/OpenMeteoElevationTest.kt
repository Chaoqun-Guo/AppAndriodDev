package com.gogogo.appgo

import com.gogogo.appgo.domain.weather.OpenMeteoElevationClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenMeteoElevationTest {

    @Test
    fun buildRequestUrl_usesHttpsAndCoordinates() {
        val url = OpenMeteoElevationClient.buildRequestUrl(39.963334, 116.282479)
        assertTrue(url.startsWith("https://api.open-meteo.com/v1/elevation?"))
        assertTrue(url.contains("latitude=39.96333"))
        assertTrue(url.contains("longitude=116.28248"))
    }

    @Test
    fun parseElevationJson_extractsMetersAndHandlesEmpty() {
        assertEquals(1248.5, OpenMeteoElevationClient.parseElevationJson("""{"elevation":[1248.5]}""")!!, 0.01)
        assertNull(OpenMeteoElevationClient.parseElevationJson("""{"elevation":[]}"""))
        assertNull(OpenMeteoElevationClient.parseElevationJson("invalid"))
    }

    @Test
    fun buildBatchRequestUrl_andParseList_handlesMultipleAndNulls() {
        val url = OpenMeteoElevationClient.buildBatchRequestUrl(
            listOf(39.99 to 116.18, 39.98 to 116.19, 39.97 to 116.20),
        )
        assertTrue(url.contains("latitude=39.99000,39.98000,39.97000"))
        assertTrue(url.contains("longitude=116.18000,116.19000,116.20000"))
        val parsed = OpenMeteoElevationClient.parseElevationListJson("""{"elevation":[310.0, null, 88.5]}""")
        assertEquals(3, parsed.size)
        assertEquals(310.0, parsed[0]!!, 0.01)
        assertNull(parsed[1])
        assertEquals(88.5, parsed[2]!!, 0.01)
    }
}

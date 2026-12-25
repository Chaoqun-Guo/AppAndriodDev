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
}

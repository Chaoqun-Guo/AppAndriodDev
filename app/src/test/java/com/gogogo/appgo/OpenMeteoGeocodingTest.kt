package com.gogogo.appgo

import com.gogogo.appgo.domain.weather.OpenMeteoGeocodingClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenMeteoGeocodingTest {

    @Test
    fun parseSearchJson_extractsCitiesAndElevation() {
        val sample = """
            {
              "results": [
                {
                  "id": 1816670,
                  "name": "北京",
                  "latitude": 39.9075,
                  "longitude": 116.39723,
                  "elevation": 49.0,
                  "admin1": "北京市",
                  "country": "中国"
                },
                {
                  "id": 2657928,
                  "name": "Zermatt",
                  "latitude": 46.0207,
                  "longitude": 7.7491,
                  "elevation": 1608.0,
                  "admin1": "Valais",
                  "country": "Switzerland"
                }
              ]
            }
        """.trimIndent()

        val list = OpenMeteoGeocodingClient.parseSearchJson(sample)
        assertEquals(2, list.size)
        assertEquals("北京", list[0].name)
        assertEquals(49.0, list[0].elevationMeters!!, 0.1)
        assertTrue(list[0].displaySubtitle.contains("中国"))
        assertEquals("Zermatt", list[1].name)
        assertEquals(1608.0, list[1].elevationMeters!!, 0.1)
    }
}

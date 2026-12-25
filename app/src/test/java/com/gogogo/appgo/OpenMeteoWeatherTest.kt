package com.gogogo.appgo

import com.gogogo.appgo.domain.weather.OpenMeteoWeatherClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenMeteoWeatherTest {

    @Test
    fun buildRequestUrl_usesHttpsHourlyAndEightDays() {
        val url = OpenMeteoWeatherClient.buildRequestUrl(31.230416, 121.473701)
        assertTrue(url.startsWith("https://api.open-meteo.com/v1/forecast?"))
        assertTrue(url.contains("latitude=31.23042"))
        assertTrue(url.contains("longitude=121.47370"))
        assertTrue(url.contains("wind_speed_unit=ms"))
        assertTrue(url.contains("hourly=temperature_2m"))
        assertTrue(url.contains("forecast_days=8"))
    }

    @Test
    fun parseForecastJson_parsesCurrentHourlyAndForecast() {
        val sample = """
            {
              "current": {
                "time": "2026-12-25T10:15",
                "weather_code": 2,
                "temperature_2m": 18.5,
                "relative_humidity_2m": 62,
                "apparent_temperature": 17.9,
                "precipitation": 0.2,
                "surface_pressure": 1012.4,
                "pressure_msl": 1028.5,
                "cloud_cover": 40,
                "wind_speed_10m": 3.4,
                "wind_direction_10m": 180,
                "wind_gusts_10m": 6.1,
                "uv_index": 2.5,
                "visibility": 12500.0,
                "dew_point_2m": 11.1
              },
              "hourly": {
                "time": ["2026-12-25T09:00", "2026-12-25T10:00", "2026-12-25T11:00", "2026-12-25T12:00"],
                "temperature_2m": [16.0, 18.5, 19.2, 20.0],
                "precipitation_probability": [10, 20, 75, 40],
                "wind_speed_10m": [2.0, 3.4, 6.2, 4.0],
                "weather_code": [1, 2, 95, 61]
              },
              "daily": {
                "time": ["2026-12-25", "2026-12-26", "2026-12-27", "2026-12-28"],
                "weather_code": [0, 2, 61, 95],
                "temperature_2m_min": [8.0, 7.5, 6.0, 5.2],
                "temperature_2m_max": [18.5, 16.0, 13.0, 11.8],
                "precipitation_sum": [0.0, 0.5, 4.2, 12.0],
                "precipitation_probability_max": [10, 25, 70, 95],
                "uv_index_max": [3.0, 2.5, 1.8, 1.2],
                "wind_speed_10m_max": [3.5, 4.0, 5.5, 7.2],
                "wind_gusts_10m_max": [6.0, 7.5, 9.0, 12.5],
                "wind_direction_10m_dominant": [180, 200, 220, 240],
                "sunrise": ["2026-12-25T06:51", "2026-12-26T06:51", "2026-12-27T06:52", "2026-12-28T06:52"],
                "sunset": ["2026-12-25T16:59", "2026-12-26T17:00", "2026-12-27T17:00", "2026-12-28T17:01"]
              }
            }
        """.trimIndent()

        val result = OpenMeteoWeatherClient.parseForecastJson(sample, nowMillis = 1_798_000_000_000L)
        val snap = result.snapshot
        assertEquals("Open-Meteo · 多云", snap.source)
        assertEquals(18.5f, snap.temperatureC!!, 0.01f)
        assertEquals(1028.5f, snap.seaLevelPressureHpa!!, 0.01f)
        assertEquals(62, snap.humidityPercent)
        assertEquals(12.5f, snap.visibilityKm!!, 0.01f)
        assertEquals("06:51", snap.sunriseTimeText)
        assertEquals("16:59", snap.sunsetTimeText)

        // Hourly aligns to current hour 10:00 (skips 09:00)
        assertEquals(3, result.hourly24h.size)
        assertEquals("10:00", result.hourly24h[0].timeText)
        assertEquals(75, result.hourly24h[1].precipProbabilityPercent)
        assertEquals("雷阵雨", result.hourly24h[1].weatherLabel)

        val advice = OpenMeteoWeatherClient.buildOutdoorAdvice(snap, result.hourly24h)
        assertTrue(advice.any { it.level == "DANGER" && it.title.contains("雷暴") })
        assertTrue(advice.any { it.title.contains("降水概率高") })

        assertEquals(3, result.forecast3d.size)
        assertEquals("2026-12-26", result.forecast3d[0].dateText)
        assertEquals("多云", result.forecast3d[0].weatherLabel)
        assertEquals(25, result.forecast3d[0].precipProbabilityPercent)
        assertEquals(2.5f, result.forecast3d[0].uvIndexMax!!, 0.01f)
        assertEquals("06:51", result.forecast3d[0].sunriseTimeText)
        assertEquals("17:00", result.forecast3d[0].sunsetTimeText)
    }

    @Test
    fun computeRemainingDaylight_handlesBeforeDuringApproachingAndAfter() {
        val before = OpenMeteoWeatherClient.computeRemainingDaylight("07:00", "17:00", 6 * 60 + 15)
        assertEquals("距日出 45m", before?.label)
        assertEquals(false, before?.isApproachingSunset)

        val mid = OpenMeteoWeatherClient.computeRemainingDaylight("07:00", "17:00", 14 * 60 + 30)
        assertEquals("距日落 2h 30m", mid?.label)
        assertEquals(false, mid?.isApproachingSunset)

        val dusk = OpenMeteoWeatherClient.computeRemainingDaylight("07:00", "17:00", 16 * 60 + 20)
        assertEquals("距日落 40m", dusk?.label)
        assertEquals(true, dusk?.isApproachingSunset)

        val night = OpenMeteoWeatherClient.computeRemainingDaylight("07:00", "17:00", 18 * 60)
        assertEquals("已日落", night?.label)
        assertEquals(true, night?.isApproachingSunset)
    }
}

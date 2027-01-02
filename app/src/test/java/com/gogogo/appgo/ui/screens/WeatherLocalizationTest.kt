package com.gogogo.appgo.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherLocalizationTest {

    @Test
    fun detectsNightTimesRelativeToSunriseAndSunset() {
        assertTrue(isNightClockTime("05:30", "07:36", "17:00"))
        assertTrue(isNightClockTime("17:00", "07:36", "17:00"))
        assertTrue(isNightClockTime("19:46", "07:36", "17:00"))
        assertFalse(isNightClockTime("07:36", "07:36", "17:00"))
        assertFalse(isNightClockTime("12:15", "07:36", "17:00"))
        assertFalse(isNightClockTime("bad", "07:36", "17:00"))
        assertFalse(isNightClockTime("19:46", "--", "--"))
    }

    @Test
    fun switchesClearAndPartlyCloudyEmojiAtNight() {
        assertEquals("☀", wxEmoji("晴", isNight = false))
        assertEquals("🌙", wxEmoji("晴", isNight = true))
        assertEquals("🌙", wxEmoji("Open-Meteo · 大部晴朗", isNight = true))
        assertEquals("⛅", wxEmoji("多云", isNight = false))
        assertEquals("☁", wxEmoji("多云", isNight = true))
        assertEquals("🌧", wxEmoji("小雨", isNight = true))
        assertEquals("❄", wxEmoji("小雪", isNight = true))
    }
}

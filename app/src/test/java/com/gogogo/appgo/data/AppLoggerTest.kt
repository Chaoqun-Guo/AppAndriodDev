package com.gogogo.appgo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLoggerTest {

    @Test
    fun recordsAndBoundsEntriesAndClearsCleanly() {
        AppLogger.clear()
        AppLogger.warn("WeatherCache", "corrupt json", IllegalStateException("bad"))
        val snap = AppLogger.snapshot()
        assertEquals(1, snap.size)
        assertTrue(snap[0].contains("[W/WeatherCache] corrupt json"))
        assertTrue(snap[0].contains("IllegalStateException: bad"))

        repeat(150) { i -> AppLogger.error("IO", "err-$i") }
        val bounded = AppLogger.snapshot()
        assertEquals(120, bounded.size)
        assertTrue(bounded.last().contains("err-149"))

        AppLogger.clear()
        assertTrue(AppLogger.snapshot().isEmpty())
    }
}

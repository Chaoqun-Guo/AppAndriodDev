package com.gogogo.appgo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AppLoggerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun recordsAndBoundsEntriesAndClearsCleanly() {
        val dir = tempFolder.newFolder("logs")
        AppLogger.install(dir)
        AppLogger.clear()
        AppLogger.warn("WeatherCache", "corrupt json", IllegalStateException("bad"))
        val snap = AppLogger.snapshot()
        assertEquals(1, snap.size)
        assertTrue(snap[0].contains("[W/WeatherCache] corrupt json"))
        assertTrue(snap[0].contains("IllegalStateException: bad"))

        repeat(165) { i -> AppLogger.error("IO", "err-$i") }
        val bounded = AppLogger.snapshot()
        assertEquals(150, bounded.size)
        assertTrue(bounded.first().contains("err-15"))
        assertTrue(bounded.last().contains("err-164"))

        // Verify persistence and restart reload from app_logger.txt
        val persisted = File(dir, "app_logger.txt").readLines(Charsets.UTF_8)
        assertEquals(150, persisted.size)
        assertTrue(persisted.last().contains("err-164"))
        AppLogger.install(dir)
        assertEquals(150, AppLogger.snapshot().size)
        assertTrue(AppLogger.snapshot().last().contains("err-164"))

        AppLogger.clear()
        assertTrue(AppLogger.snapshot().isEmpty())
    }
}

package com.gogogo.appgo.domain.stats

import com.gogogo.appgo.model.GpsLogFileItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OutdoorMilestonesTest {

    @Test
    fun emptyFilesReturnZeroProgress() {
        val report = OutdoorMilestones.compute(emptyList())
        assertEquals(0, report.unlockedCount)
        assertEquals(6, report.badges.size)
        assertFalse(report.badges.any { it.unlocked })
    }

    @Test
    fun computesUnlockedBadgesAndPersonalBests() {
        val items = listOf(
            GpsLogFileItem("a.gpx", 1L, 1L, 100L, totalDistanceMeters = 4_000.0, totalElevationGainMeters = 300.0, durationSeconds = 3600L),
            GpsLogFileItem("b.gpx", 2L, 2L, 200L, totalDistanceMeters = 8_500.0, totalElevationGainMeters = 900.0, durationSeconds = 7200L),
        )
        val report = OutdoorMilestones.compute(items)
        // Total: 2 tracks, 12.5 km, 1200 m climb -> FIRST_TRACK, TEN_KM, CLIMBER_1K unlocked (3)
        assertEquals(3, report.unlockedCount)
        assertTrue(report.badges.first { it.id == MilestoneId.TEN_KM }.unlocked)
        assertTrue(report.badges.first { it.id == MilestoneId.CLIMBER_1K }.unlocked)
        assertFalse(report.badges.first { it.id == MilestoneId.FIFTY_KM }.unlocked)
        assertEquals("b.gpx", report.personalBests.longestDistanceFile?.name)
        assertEquals("b.gpx", report.personalBests.biggestClimbFile?.name)
        assertEquals("b.gpx", report.personalBests.longestDurationFile?.name)
    }
}

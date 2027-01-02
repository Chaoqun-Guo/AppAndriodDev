package com.gogogo.appgo.domain.checklist

import com.gogogo.appgo.model.GpsLogFileItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GearMileageTrackerTest {

    private fun track(name: String, distMeters: Double, durSec: Long, ts: Long) = GpsLogFileItem(
        name = name,
        createdAtMillis = ts,
        lastModifiedMillis = ts,
        sizeBytes = 1000L,
        totalDistanceMeters = distMeters,
        durationSeconds = durSec,
    )

    @Test
    fun filtersByStartTimeAndCategoryAndFlagsThreshold() {
        val tracks = listOf(
            track("old_hike.gpx", 50_000.0, 36_000L, 100L),
            track("new_hike.gpx", 90_000.0, 72_000L, 1000L),
            track("drive_trip.gpx", 120_000.0, 7_200L, 2000L),
        )
        val shoes = GearMileageItem("s1", "越野跑鞋", startEpochMillis = 500L, limitKm = 100.0, categoryFilter = "HIKE")
        val p = GearMileageTracker.computeProgress(shoes, tracks)
        assertEquals(90.0, p.usedKm, 1e-6)
        assertTrue(p.isWarning)
        assertFalse(p.isOverLimit)

        val poles = shoes.copy(limitKm = 80.0)
        assertTrue(GearMileageTracker.computeProgress(poles, tracks).isOverLimit)
    }

    @Test
    fun jsonRoundTripPreservesItems() {
        val original = listOf(
            GearMileageItem("1", "登山鞋", 123456L, 600.0, "HIKE"),
            GearMileageItem("2", "链条", 987654L, 1500.0, "BIKE"),
        )
        val decoded = GearMileageTracker.fromJson(GearMileageTracker.toJson(original))
        assertEquals(original, decoded)
    }
}

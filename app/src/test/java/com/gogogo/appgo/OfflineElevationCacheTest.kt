package com.gogogo.appgo

import com.gogogo.appgo.data.CrossSectionAxis
import com.gogogo.appgo.data.OfflineDemGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineElevationCacheTest {

    private fun syntheticHillGrid(): OfflineDemGrid {
        // 3x3 grid peaking at center (500m), sloping down to edges (100m..200m)
        return OfflineDemGrid(
            regionId = 42L,
            north = 40.10,
            south = 40.00,
            east = 116.20,
            west = 116.10,
            rows = 3,
            cols = 3,
            values = listOf(
                100.0, 200.0, 100.0,
                200.0, 500.0, 300.0,
                100.0, 150.0, 120.0,
            ),
            updatedAtMillis = 123456789L,
        )
    }

    @Test
    fun sampleAt_interpolatesAndRejectsOutOfBounds() {
        val g = syntheticHillGrid()
        assertEquals(500.0, g.centerElevation!!, 0.01)
        assertEquals(100.0, g.sampleAt(40.10, 116.10)!!, 0.01)
        assertEquals(300.0, g.sampleAt(40.05, 116.20)!!, 0.01)
        // Midpoint between 200 (west-mid) and 500 (center)
        assertEquals(350.0, g.sampleAt(40.05, 116.125)!!, 0.01)
        assertNull(g.sampleAt(40.20, 116.15))
    }

    @Test
    fun extremaAndCrossSectionStats_workAccurately() {
        val g = syntheticHillGrid()
        assertEquals(500.0, g.highestPoint()!!.elevationMeters, 0.01)
        assertEquals(100.0, g.lowestPoint()!!.elevationMeters, 0.01)
        assertEquals(400.0, g.reliefMeters!!, 0.01)

        val profile = g.crossSectionProfile(CrossSectionAxis.WEST_EAST, samples = 21)
        assertEquals(21, profile.size)
        val stats = OfflineDemGrid.computeStats(profile)
        assertNotNull(stats)
        assertEquals(200.0, stats!!.minElevationMeters, 0.5)
        assertEquals(500.0, stats.maxElevationMeters, 0.5)
        assertTrue(stats.gainMeters > 250.0)
        assertTrue(stats.lossMeters > 150.0)
        assertTrue(stats.distanceMeters > 7_000.0)
    }

    @Test
    fun generateContourSegments_producesInBoundsSegments() {
        val g = syntheticHillGrid()
        val segs = g.generateContourSegments(intervalMeters = 100)
        assertTrue("Expected contour segments for synthetic hill", segs.isNotEmpty())
        assertTrue(segs.all { it.lat1 in g.south..g.north && it.lat2 in g.south..g.north })
        assertTrue(segs.all { it.lon1 in g.west..g.east && it.lon2 in g.west..g.east })
        assertTrue(segs.any { it.levelMeters == 300 })
        assertTrue(segs.any { it.levelMeters == 400 })
    }

    @Test
    fun generateContourLabelPoints_placesLabelForEveryLevel() {
        val g = syntheticHillGrid()
        val segs = g.generateContourSegments(intervalMeters = 100)
        val labels = g.generateContourLabelPoints(segs, intervalMeters = 100)
        val expectedLevels = segs.map { it.levelMeters }.toSet()
        val labeledLevels = labels.map { it.levelMeters }.toSet()
        assertEquals(expectedLevels, labeledLevels)
        assertTrue(labels.all { it.latitude in g.south..g.north && it.longitude in g.west..g.east })
        assertTrue(labels.any { it.isMajor })
    }

    @Test
    fun jsonRoundTrip_preservesGridAndNulls() {
        val orig = syntheticHillGrid().copy(
            values = listOf(100.0, null, 100.0, 200.0, 500.0, 300.0, 100.0, 150.0, 120.0),
        )
        val restored = OfflineDemGrid.fromJson(orig.toJson())
        assertNotNull(restored)
        assertEquals(42L, restored!!.regionId)
        assertEquals(3, restored.rows)
        assertEquals(3, restored.cols)
        assertNull(restored.values[1])
        assertEquals(500.0, restored.values[4]!!, 0.001)
    }
}

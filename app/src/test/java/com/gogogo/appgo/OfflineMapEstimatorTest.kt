package com.gogogo.appgo

import com.gogogo.appgo.data.OfflineBasemapOption
import com.gogogo.appgo.data.OfflineMapEstimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineMapEstimatorTest {

    @Test
    fun estimate_producesValidBoundsAndIncreasingTileCounts() {
        val small = OfflineMapEstimator.estimate(
            centerLat = 39.9496,
            centerLon = 116.3312,
            radiusKm = 5,
            minZoom = 10,
            maxZoom = 13,
            basemap = OfflineBasemapOption.OPENFREEMAP_VECTOR,
        )
        val large = OfflineMapEstimator.estimate(
            centerLat = 39.9496,
            centerLon = 116.3312,
            radiusKm = 10,
            minZoom = 10,
            maxZoom = 14,
            basemap = OfflineBasemapOption.OPENFREEMAP_VECTOR,
        )

        assertTrue(small.bounds.north > 39.9496 && small.bounds.south < 39.9496)
        assertTrue(small.bounds.east > 116.3312 && small.bounds.west < 116.3312)
        assertTrue(small.tileCount > 0)
        assertTrue(large.tileCount > small.tileCount)
        assertTrue(large.estimatedMb > small.estimatedMb)
    }

    @Test
    fun normalizeBounds_andEqualityCheck_workCorrectly() {
        val b1 = OfflineMapEstimator.normalizeBounds(39.90, 116.40, 39.98, 116.25)
        assertEquals(39.98, b1.north, 1e-6)
        assertEquals(39.90, b1.south, 1e-6)
        assertEquals(116.40, b1.east, 1e-6)
        assertEquals(116.25, b1.west, 1e-6)

        val same = OfflineMapEstimator.normalizeBounds(39.9801, 116.2501, 39.9001, 116.4001)
        val different = OfflineMapEstimator.normalizeBounds(40.05, 116.25, 39.95, 116.40)
        assertTrue(b1.isRoughlyEqual(same))
        assertFalse(b1.isRoughlyEqual(different))
    }

    @Test
    fun boundsForTrack_addsCorridorPadding() {
        val pts = listOf(
            com.gogogo.appgo.model.GpsTrackPoint(39.90, 116.30, null, 0L, null),
            com.gogogo.appgo.model.GpsTrackPoint(39.95, 116.35, null, 0L, null),
        )
        val b = OfflineMapEstimator.boundsForTrack(pts, paddingKm = 2.0)!!
        assertTrue(b.north > 39.95 && b.south < 39.90)
        assertTrue(b.east > 116.35 && b.west < 116.30)
    }

    @Test
    fun estimate_accountsForStackedOverlaySources() {
        val single = OfflineMapEstimator.estimate(
            centerLat = 39.95, centerLon = 116.33, radiusKm = 5,
            minZoom = 13, maxZoom = 17, basemap = OfflineBasemapOption.OPENTOPO_RASTER,
        )
        val hiking = OfflineMapEstimator.estimate(
            centerLat = 39.95, centerLon = 116.33, radiusKm = 5,
            minZoom = 13, maxZoom = 17, basemap = OfflineBasemapOption.OPENTOPO_HIKING,
        )
        val hillshade = OfflineMapEstimator.estimate(
            centerLat = 39.95, centerLon = 116.33, radiusKm = 5,
            minZoom = 13, maxZoom = 15, basemap = OfflineBasemapOption.OPENTOPO_HILLSHADE,
        )
        assertEquals(1, single.sourceCount)
        assertEquals(2, hiking.sourceCount)
        assertEquals(single.tileCount * 2L, hiking.tileCount)
        assertEquals(3, hillshade.sourceCount)
        assertTrue(hillshade.tileCount > 0)
    }
}

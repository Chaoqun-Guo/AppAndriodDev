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
        // Stacked transparent hiking overlay adds far less than doubling full topo raster MB
        assertTrue(hiking.estimatedMb >= single.estimatedMb)
        assertTrue(hiking.estimatedMb < single.estimatedMb * 1.15)
    }

    @Test
    fun estimateBounds_matchesMeasuredRealDeviceTileCountsAndSizes() {
        // Real S23 sample: Taishan z=6..17 opentopo_hiking (actual 4770 tiles, 41.78 MB)
        val taishan = com.gogogo.appgo.data.OfflineBounds(
            north = 36.298, south = 36.208, east = 117.163, west = 117.052,
        )
        val estTaishan = OfflineMapEstimator.estimateBounds(
            bounds = taishan,
            minZoom = 6,
            maxZoom = 17,
            basemap = OfflineBasemapOption.OPENTOPO_HIKING,
        )
        assertTrue("Expected ~4770 tiles, got ${estTaishan.tileCount}", estTaishan.tileCount in 4200L..5400L)
        assertTrue("Expected ~38-46 MB (not 149 MB!), got ${estTaishan.estimatedMb}", estTaishan.estimatedMb in 32.0..50.0)

        // Real S23 sample: MacLehose z=10..15 openfreemap vector (actual 142 tiles, 14.65 MB incl. 6.23 MB resources)
        val mac = com.gogogo.appgo.data.OfflineBounds(
            north = 22.419587, south = 22.238713, east = 114.374243, west = 114.180017,
        )
        val estMac = OfflineMapEstimator.estimateBounds(
            bounds = mac,
            minZoom = 10,
            maxZoom = 15,
            basemap = OfflineBasemapOption.OPENFREEMAP_VECTOR,
        )
        assertEquals(142L, estMac.tileCount)
        assertTrue("Expected ~14.6 MB, got ${estMac.estimatedMb}", estMac.estimatedMb in 13.0..16.5)

        // Real S23 sample: Chongqing z=10..15 opentopo_hiking (actual 1114 tiles, 12.33 MB)
        val cq = com.gogogo.appgo.data.OfflineBounds(
            north = 29.605, south = 29.515, east = 106.605, west = 106.501,
        )
        val estCq = OfflineMapEstimator.estimateBounds(
            bounds = cq,
            minZoom = 10,
            maxZoom = 15,
            basemap = OfflineBasemapOption.OPENTOPO_HIKING,
        )
        assertTrue("Expected ~1114 tiles (z+1 shift!), got ${estCq.tileCount}", estCq.tileCount in 900L..1400L)
        assertTrue("Expected ~11-16 MB, got ${estCq.estimatedMb}", estCq.estimatedMb in 9.0..18.0)
    }

    @Test
    fun validateDownloadLimit_enforcesOpenFreeMapTileAndSizeCaps() {
        val dummyBounds = com.gogogo.appgo.data.OfflineBounds(39.95, 39.90, 116.38, 116.30)
        assertEquals(
            com.gogogo.appgo.data.OfflineLimitViolation.NONE,
            OfflineMapEstimator.validateDownloadLimit(
                OfflineBasemapOption.OPENFREEMAP_VECTOR,
                com.gogogo.appgo.data.OfflineTileEstimate(tileCount = 500, estimatedMb = 35.0, bounds = dummyBounds),
            ),
        )
        assertEquals(
            com.gogogo.appgo.data.OfflineLimitViolation.OPENFREEMAP_TILE_LIMIT,
            OfflineMapEstimator.validateDownloadLimit(
                OfflineBasemapOption.OPENFREEMAP_VECTOR,
                com.gogogo.appgo.data.OfflineTileEstimate(tileCount = 3001, estimatedMb = 45.0, bounds = dummyBounds),
            ),
        )
        assertEquals(
            com.gogogo.appgo.data.OfflineLimitViolation.OPENFREEMAP_SIZE_LIMIT,
            OfflineMapEstimator.validateDownloadLimit(
                OfflineBasemapOption.OPENFREEMAP_VECTOR,
                com.gogogo.appgo.data.OfflineTileEstimate(tileCount = 800, estimatedMb = 50.1, bounds = dummyBounds),
            ),
        )
        // Raster baselines are not subject to OpenFreeMap's specific 50MB vector policy check here
        assertEquals(
            com.gogogo.appgo.data.OfflineLimitViolation.NONE,
            OfflineMapEstimator.validateDownloadLimit(
                OfflineBasemapOption.OPENTOPO_HIKING,
                com.gogogo.appgo.data.OfflineTileEstimate(tileCount = 4770, estimatedMb = 41.8, bounds = dummyBounds),
            ),
        )
    }
}

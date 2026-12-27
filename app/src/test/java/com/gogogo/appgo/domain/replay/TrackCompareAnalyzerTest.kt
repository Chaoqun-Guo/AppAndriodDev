package com.gogogo.appgo.domain.replay

import com.gogogo.appgo.model.GpsTrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackCompareAnalyzerTest {

    private fun pt(lat: Double, lon: Double, alt: Double?, t: Long = 0L) = GpsTrackPoint(
        latitude = lat,
        longitude = lon,
        altitudeMeters = alt,
        speedMps = 1.2,
        timestampMillis = t,
    )

    @Test
    fun buildElevationProfileAccumulatesDistanceAndDownsamples() {
        val points = (0..250).map { i ->
            pt(39.9 + i * 0.0001, 116.3, 100.0 + i * 0.5, i * 1000L)
        }
        val profile = TrackCompareAnalyzer.buildElevationProfile(points, maxSamples = 60)
        assertEquals(60, profile.size)
        assertEquals(0.0, profile.first().first, 1e-6)
        assertTrue(profile.last().first > 2500.0)
        assertEquals(100.0, profile.first().second, 1e-6)
        assertEquals(225.0, profile.last().second, 1e-6)
    }

    @Test
    fun computeGeoBoundsUnionsMultipleTracksAndHandlesEmpty() {
        assertNull(TrackCompareAnalyzer.computeGeoBounds(emptyList()))
        val t1 = TrackCompareSeries(
            id = "1",
            label = "A",
            points = listOf(pt(39.90, 116.30, 50.0), pt(39.95, 116.35, 120.0)),
            totalDistanceMeters = 5000.0,
            durationSeconds = 3600,
            elevationGainMeters = 70.0,
            elevationLossMeters = 0.0,
            minElevationMeters = 50.0,
            maxElevationMeters = 120.0,
            averagePaceSecondsPerKm = 720,
            elevationProfile = listOf(0.0 to 50.0, 5000.0 to 120.0),
        )
        val t2 = t1.copy(
            id = "2",
            label = "B",
            points = listOf(pt(39.88, 116.32, 60.0), pt(39.92, 116.40, 180.0)),
        )
        val bounds = TrackCompareAnalyzer.computeGeoBounds(listOf(t1, t2))
        assertNotNull(bounds)
        assertEquals(39.88, bounds!!.minLat, 1e-6)
        assertEquals(39.95, bounds.maxLat, 1e-6)
        assertEquals(116.30, bounds.minLon, 1e-6)
        assertEquals(116.40, bounds.maxLon, 1e-6)
    }

    @Test
    fun computeElevationBoundsPadsFlatTracks() {
        val flat = TrackCompareSeries(
            id = "f",
            label = "Flat",
            points = emptyList(),
            totalDistanceMeters = 1000.0,
            durationSeconds = 600,
            elevationGainMeters = 0.0,
            elevationLossMeters = 0.0,
            minElevationMeters = 100.0,
            maxElevationMeters = 100.0,
            averagePaceSecondsPerKm = 600,
            elevationProfile = listOf(0.0 to 100.0, 1000.0 to 100.0),
        )
        val bounds = TrackCompareAnalyzer.computeElevationBounds(listOf(flat))
        assertNotNull(bounds)
        assertTrue(bounds!!.second - bounds.first >= 10.0)
    }

    @Test
    fun projectEquirectangularPreservesNorthUpEastRight() {
        val bounds = GeoBounds(minLat = 39.0, maxLat = 40.0, minLon = 116.0, maxLon = 117.0)
        val sw = TrackCompareAnalyzer.projectEquirectangular(39.0, 116.0, bounds, 300f, 300f, 20f)
        val ne = TrackCompareAnalyzer.projectEquirectangular(40.0, 117.0, bounds, 300f, 300f, 20f)
        assertTrue(ne.first > sw.first)
        assertTrue(ne.second < sw.second)
        assertTrue(sw.first >= 19.9f && ne.first <= 280.1f)
        assertTrue(ne.second >= 19.9f && sw.second <= 280.1f)
    }
}

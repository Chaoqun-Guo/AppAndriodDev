package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.CoordTransform
import com.gogogo.appgo.domain.replay.ReplayDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoordTransformTest {

    @Test
    fun roundTripBeijingIsSubMeterAccurate() {
        val wgsLat = 39.908722
        val wgsLon = 116.397496
        val (gcjLat, gcjLon) = CoordTransform.wgs84ToGcj02(wgsLat, wgsLon)
        // GCJ-02 offset in Beijing is several hundred meters
        val shift = ReplayDomain.haversineMeters(wgsLat, wgsLon, gcjLat, gcjLon)
        assertTrue("Expected noticeable GCJ-02 offset, got $shift m", shift > 200.0 && shift < 1000.0)

        val (backLat, backLon) = CoordTransform.gcj02ToWgs84(gcjLat, gcjLon)
        val errorMeters = ReplayDomain.haversineMeters(wgsLat, wgsLon, backLat, backLon)
        assertTrue("Round-trip error should be < 0.5m, got $errorMeters m", errorMeters < 0.5)
    }

    @Test
    fun outsideChinaIsIdentity() {
        val lat = 46.5197
        val lon = 6.6323
        val (gcjLat, gcjLon) = CoordTransform.wgs84ToGcj02(lat, lon)
        assertEquals(lat, gcjLat, 1e-9)
        assertEquals(lon, gcjLon, 1e-9)
        val (backLat, backLon) = CoordTransform.gcj02ToWgs84(lat, lon)
        assertEquals(lat, backLat, 1e-9)
        assertEquals(lon, backLon, 1e-9)
    }
}

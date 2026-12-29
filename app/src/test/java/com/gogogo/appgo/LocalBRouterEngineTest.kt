package com.gogogo.appgo

import com.gogogo.appgo.data.LocalBRouterEngine
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalBRouterEngineTest {

    @Test
    fun coordinateConversion_roundTripsWithinMicrodegree() {
        val lat = 39.955482
        val lon = 116.300219
        val iLat = LocalBRouterEngine.toILat(lat)
        val iLon = LocalBRouterEngine.toILon(lon)
        assertEquals(lat, LocalBRouterEngine.fromILat(iLat), 1e-6)
        assertEquals(lon, LocalBRouterEngine.fromILon(iLon), 1e-6)

        val sLat = -33.868820
        val wLon = -70.669265
        assertEquals(sLat, LocalBRouterEngine.fromILat(LocalBRouterEngine.toILat(sLat)), 1e-6)
        assertEquals(wLon, LocalBRouterEngine.fromILon(LocalBRouterEngine.toILon(wLon)), 1e-6)
    }
}

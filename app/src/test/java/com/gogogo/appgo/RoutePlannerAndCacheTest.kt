package com.gogogo.appgo

import com.gogogo.appgo.data.BRouterProfile
import com.gogogo.appgo.data.FavoritePlace
import com.gogogo.appgo.data.FavoritePlacesStore
import com.gogogo.appgo.data.OfflineRouteCache
import com.gogogo.appgo.model.GpsTrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutePlannerAndCacheTest {

    @Test
    fun favoritePlacesStore_roundTripsJson() {
        val items = listOf(
            FavoritePlace("a1", "香山鬼见愁", 39.9923, 116.1856, 1700000000000L),
            FavoritePlace("b2", "公司", 39.9581, 116.3012, 1700000005000L),
        )
        val encoded = FavoritePlacesStore.encodeJson(items)
        val decoded = FavoritePlacesStore.decodeJson(encoded)
        assertEquals(2, decoded.size)
        assertEquals("香山鬼见愁", decoded[0].name)
        assertEquals(39.9923, decoded[0].latitude, 1e-6)
        assertEquals("b2", decoded[1].id)
    }

    @Test
    fun offlineRouteCache_keySeparatesProfilesAndOrderAndRoundTrips() {
        val wpts = listOf(39.95001 to 116.30001, 39.96002 to 116.31002)
        val keyHike = OfflineRouteCache.buildCacheKey(wpts, BRouterProfile.HIKING_MOUNTAIN)
        val keyBike = OfflineRouteCache.buildCacheKey(wpts, BRouterProfile.FASTBIKE)
        val keyRev = OfflineRouteCache.buildCacheKey(wpts.reversed(), BRouterProfile.HIKING_MOUNTAIN)
        assertNotEquals(keyHike, keyBike)
        assertNotEquals(keyHike, keyRev)

        val pts = listOf(
            GpsTrackPoint(39.95, 116.30, 50.0, 0L, null),
            GpsTrackPoint(39.955, 116.305, null, 0L, null),
            GpsTrackPoint(39.96, 116.31, 68.5, 0L, null),
        )
        val raw = OfflineRouteCache.encodeRoute(BRouterProfile.FASTBIKE, pts)
        val decoded = OfflineRouteCache.decodeRoute(raw)
        assertEquals(3, decoded.size)
        assertEquals(50.0, decoded[0].altitudeMeters!!, 1e-6)
        assertTrue(decoded[1].altitudeMeters == null)
        assertEquals(68.5, decoded[2].altitudeMeters!!, 1e-6)
    }
}

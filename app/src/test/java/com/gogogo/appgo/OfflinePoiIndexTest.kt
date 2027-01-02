package com.gogogo.appgo

import com.gogogo.appgo.data.FavoritePlace
import com.gogogo.appgo.data.FavoritePlaceCategory
import com.gogogo.appgo.domain.navigation.OfflinePoiCategory
import com.gogogo.appgo.domain.navigation.OfflinePoiIndex
import com.gogogo.appgo.domain.navigation.OfflinePoiSource
import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.WaypointCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflinePoiIndexTest {

    @Test
    fun query_deduplicatesPrefersFavoritesAndSortsNearestFirst() {
        val favPeak = OfflinePoiIndex.fromFavorite(
            FavoritePlace("1", "香山鬼见愁", 39.9920, 116.1850, category = FavoritePlaceCategory.PEAK),
        )
        val dupWpt = OfflinePoiIndex.fromWaypoint(
            trackName = "2026_香山",
            waypoint = GpsWaypoint(
                name = "香山鬼见愁",
                category = WaypointCategory.VIEW,
                note = "顶峰",
                latitude = 39.99205,
                longitude = 116.18505,
                altitudeMeters = 557.0,
                timestampMillis = 1000L,
            ),
            index = 0,
        )
        val farCamp = OfflinePoiIndex.fromWaypoint(
            trackName = "2026_海坨",
            waypoint = GpsWaypoint(
                name = "鞍部营地",
                category = WaypointCategory.CAMP,
                note = "避风",
                latitude = 40.5500,
                longitude = 115.8000,
                altitudeMeters = 1950.0,
                timestampMillis = 2000L,
            ),
            index = 1,
        )
        val nearSpring = OfflinePoiIndex.fromWaypoint(
            trackName = "2026_西山",
            waypoint = GpsWaypoint(
                name = "樱桃沟水源",
                category = WaypointCategory.WATER,
                note = "山泉",
                latitude = 39.9980,
                longitude = 116.2050,
                altitudeMeters = 220.0,
                timestampMillis = 3000L,
            ),
            index = 2,
        )

        val all = OfflinePoiIndex.query(
            items = listOf(dupWpt, farCamp, favPeak, nearSpring),
            currentLatLon = 39.9950 to 116.2040,
            currentAltMeters = 120.0,
        )
        assertEquals(3, all.size)
        // Nearest is 樱桃沟水源
        assertEquals("樱桃沟水源", all[0].item.name)
        assertEquals(100.0, all[0].elevationDeltaMeters ?: 0.0, 0.1)
        assertNotNull(all[0].bearingDegrees)
        // Dedup kept favorite over waypoint
        val peak = all.first { it.item.name == "香山鬼见愁" }
        assertEquals(OfflinePoiSource.FAVORITE, peak.item.source)

        val peaksOnly = OfflinePoiIndex.query(
            items = listOf(dupWpt, farCamp, favPeak, nearSpring),
            currentLatLon = 39.9950 to 116.2040,
            currentAltMeters = 120.0,
            category = OfflinePoiCategory.PEAK,
        )
        assertEquals(1, peaksOnly.size)
        assertEquals("香山鬼见愁", peaksOnly[0].item.name)

        val byNote = OfflinePoiIndex.query(
            items = listOf(dupWpt, farCamp, favPeak, nearSpring),
            currentLatLon = null,
            currentAltMeters = null,
            searchQuery = "避风",
        )
        assertEquals(1, byNote.size)
        assertEquals("鞍部营地", byNote[0].item.name)
        assertTrue(byNote[0].distanceMeters == null)
    }

    @Test
    fun initialBearingDegrees_pointsCardinalDirections() {
        assertEquals(0f, OfflinePoiIndex.initialBearingDegrees(39.0, 116.0, 40.0, 116.0), 0.5f)
        assertEquals(90f, OfflinePoiIndex.initialBearingDegrees(39.0, 116.0, 39.0, 117.0), 0.5f)
        assertEquals(180f, OfflinePoiIndex.initialBearingDegrees(40.0, 116.0, 39.0, 116.0), 0.5f)
        assertEquals(270f, OfflinePoiIndex.initialBearingDegrees(39.0, 117.0, 39.0, 116.0), 0.5f)
    }
}

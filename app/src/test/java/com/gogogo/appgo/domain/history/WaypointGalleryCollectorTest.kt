package com.gogogo.appgo.domain.history

import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.WaypointCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaypointGalleryCollectorTest {

    private fun wpt(
        name: String,
        cat: WaypointCategory,
        ts: Long,
        photo: String? = null,
    ) = GpsWaypoint(
        name = name,
        category = cat,
        note = "",
        latitude = 39.9,
        longitude = 116.3,
        altitudeMeters = 500.0,
        timestampMillis = ts,
        photoFileName = photo,
    )

    @Test
    fun filtersCountsAndSortsWaypointsCorrectly() {
        val items = listOf(
            GalleryWaypointItem("a.gpx", "Track A", wpt("Spring", WaypointCategory.WATER, 100L, photo = "p1.jpg")),
            GalleryWaypointItem("a.gpx", "Track A", wpt("Camp", WaypointCategory.CAMP, 300L)),
            GalleryWaypointItem("b.gpx", "Track B", wpt("Peak", WaypointCategory.VIEW, 200L, photo = "p2.jpg")),
        )

        val sorted = WaypointGalleryCollector.sortNewestFirst(items)
        assertEquals(listOf("Camp", "Peak", "Spring"), sorted.map { it.waypoint.name })

        val counts = WaypointGalleryCollector.countByCategory(items)
        assertEquals(1, counts[WaypointCategory.WATER])
        assertEquals(1, counts[WaypointCategory.CAMP])
        assertEquals(1, counts[WaypointCategory.VIEW])

        val photoItems = WaypointGalleryCollector.filterItems(items, photosOnly = true)
        assertEquals(2, photoItems.size)
        assertTrue(photoItems.all { it.hasPhoto })

        val waterPhoto = WaypointGalleryCollector.filterItems(items, category = WaypointCategory.WATER, photosOnly = true)
        assertEquals(listOf("Spring"), waterPhoto.map { it.waypoint.name })
    }
}

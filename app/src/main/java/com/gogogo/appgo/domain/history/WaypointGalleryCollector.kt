package com.gogogo.appgo.domain.history

import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.WaypointCategory

data class GalleryWaypointItem(
    val fileName: String,
    val trackLabel: String,
    val waypoint: GpsWaypoint,
) {
    val hasPhoto: Boolean
        get() = !waypoint.photoFileName.isNullOrBlank()
}

/**
 * Pure Kotlin filter & aggregation helpers for the History waypoint/photo gallery.
 */
object WaypointGalleryCollector {

    fun filterItems(
        items: List<GalleryWaypointItem>,
        category: WaypointCategory? = null,
        photosOnly: Boolean = false,
    ): List<GalleryWaypointItem> = items.filter { item ->
        val matchesCategory = category == null || item.waypoint.category == category
        val matchesPhoto = !photosOnly || item.hasPhoto
        matchesCategory && matchesPhoto
    }

    fun countByCategory(items: List<GalleryWaypointItem>): Map<WaypointCategory, Int> =
        items.groupingBy { it.waypoint.category }.eachCount()

    fun sortNewestFirst(items: List<GalleryWaypointItem>): List<GalleryWaypointItem> =
        items.sortedByDescending { it.waypoint.timestampMillis }
}

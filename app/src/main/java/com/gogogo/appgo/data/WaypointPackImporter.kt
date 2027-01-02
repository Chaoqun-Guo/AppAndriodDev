package com.gogogo.appgo.data

import com.gogogo.appgo.domain.navigation.OfflinePoiCategory
import com.gogogo.appgo.domain.navigation.OfflinePoiIndex
import java.io.ByteArrayInputStream

data class ImportedPoiDraft(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val category: FavoritePlaceCategory,
)

data class WaypointImportSummary(
    val importedCount: Int,
    val skippedDuplicateCount: Int,
    val formatLabel: String,
)

/**
 * Imports GPX / KML / GeoJSON waypoint packs into [FavoritePlacesStore] by reusing the
 * existing XXE-hardened [TrackImportParser] and [GpxParser] pipeline.
 */
object WaypointPackImporter {
    const val MAX_PACK_BYTES = 10 * 1024 * 1024 // 10 MB safety cap

    fun parseWaypoints(
        suggestedName: String,
        rawBytes: ByteArray,
        convertGcj02ToWgs84: Boolean = false,
    ): Result<Pair<TrackImportFormat, List<ImportedPoiDraft>>> = runCatching {
        require(rawBytes.isNotEmpty()) { "Empty file" }
        require(rawBytes.size <= MAX_PACK_BYTES) { "File exceeds 10 MB limit" }
        val normalized = TrackImportParser.parseToCanonicalGpx(
            suggestedName = suggestedName,
            rawBytes = rawBytes,
            convertGcj02ToWgs84 = convertGcj02ToWgs84,
        ).getOrThrow()
        val detail = GpxParser.parse(
            fileName = "${normalized.baseName}.gpx",
            inputStream = ByteArrayInputStream(normalized.gpxBytes),
        )
        val drafts = detail.waypoints.mapNotNull { wpt ->
            if (!wpt.latitude.isFinite() || !wpt.longitude.isFinite()) return@mapNotNull null
            if (wpt.latitude !in -90.0..90.0 || wpt.longitude !in -180.0..180.0) return@mapNotNull null
            val cat = when (OfflinePoiIndex.mapWaypointCategory(wpt.category, wpt.name)) {
                OfflinePoiCategory.PEAK -> FavoritePlaceCategory.PEAK
                OfflinePoiCategory.WATER -> FavoritePlaceCategory.WATER
                OfflinePoiCategory.CAMP -> FavoritePlaceCategory.CAMP
                OfflinePoiCategory.PARKING -> FavoritePlaceCategory.PARKING
                else -> FavoritePlaceCategory.GENERAL
            }
            ImportedPoiDraft(
                name = wpt.name.trim().ifBlank { "%.4f, %.4f".format(wpt.latitude, wpt.longitude) }.take(36),
                latitude = wpt.latitude,
                longitude = wpt.longitude,
                category = cat,
            )
        }
        normalized.format to drafts
    }

    /** Exports saved favorites and offline POIs as a standard GPX 1.1 waypoint pack for team sharing. */
    fun exportToGpx(items: List<com.gogogo.appgo.domain.navigation.OfflinePoiItem>): String {
        fun esc(raw: String): String = raw
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<gpx version="1.1" creator="AppGo" xmlns="http://www.topografix.com/GPX/1/1">""")
            items.forEach { item ->
                val sym = when (item.category) {
                    OfflinePoiCategory.PEAK -> "Summit"
                    OfflinePoiCategory.WATER -> "Water Source"
                    OfflinePoiCategory.CAMP -> "Campground"
                    OfflinePoiCategory.PARKING -> "Parking Area"
                    else -> "Flag"
                }
                append("""  <wpt lat="${item.latitude}" lon="${item.longitude}">""")
                item.elevationMeters?.takeIf { it.isFinite() }?.let { append("<ele>$it</ele>") }
                append("<name>${esc(item.name)}</name>")
                append("<sym>$sym</sym>")
                if (item.note.isNotBlank()) append("<desc>${esc(item.note)}</desc>")
                appendLine("</wpt>")
            }
            appendLine("</gpx>")
        }
    }

    fun importIntoFavorites(
        context: android.content.Context,
        suggestedName: String,
        rawBytes: ByteArray,
        convertGcj02ToWgs84: Boolean = false,
    ): Result<WaypointImportSummary> = runCatching {
        val (format, drafts) = parseWaypoints(suggestedName, rawBytes, convertGcj02ToWgs84).getOrThrow()
        val existingBefore = FavoritePlacesStore.getAll(context)
        var imported = 0
        var skipped = 0
        drafts.forEach { draft ->
            val isDup = existingBefore.any { e ->
                kotlin.math.abs(e.latitude - draft.latitude) < 0.00015 &&
                    kotlin.math.abs(e.longitude - draft.longitude) < 0.00015
            }
            if (isDup) {
                skipped += 1
            } else {
                FavoritePlacesStore.addOrUpdate(
                    context = context,
                    name = draft.name,
                    latitude = draft.latitude,
                    longitude = draft.longitude,
                    category = draft.category,
                )
                imported += 1
            }
        }
        WaypointImportSummary(
            importedCount = imported,
            skippedDuplicateCount = skipped,
            formatLabel = format.label,
        )
    }
}

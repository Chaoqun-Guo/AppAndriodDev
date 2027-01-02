package com.gogogo.appgo.data

import android.content.Context
import com.gogogo.appgo.domain.navigation.OfflinePoiIndex
import com.gogogo.appgo.domain.navigation.OfflinePoiItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Read-only local loader aggregating saved [FavoritePlace] items and waypoints
 * from all stored GPX tracks in `files/gps_logs/`. Never modifies user tracks.
 */
object OfflinePoiRepository {
    private const val MAX_TRACKS_TO_SCAN = 120

    suspend fun loadAll(context: Context): List<OfflinePoiItem> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val results = mutableListOf<OfflinePoiItem>()
        FavoritePlacesStore.getAll(appCtx).forEach { fav ->
            results += OfflinePoiIndex.fromFavorite(fav)
        }
        val logsDir = File(appCtx.filesDir, "gps_logs")
        if (logsDir.exists() && logsDir.isDirectory) {
            val gpxFiles = logsDir.listFiles()
                ?.filter { it.isFile && it.extension.lowercase(Locale.ROOT) == "gpx" }
                ?.sortedByDescending { it.lastModified() }
                ?.take(MAX_TRACKS_TO_SCAN)
                .orEmpty()
            gpxFiles.forEach { file ->
                runCatching {
                    val parsed = file.inputStream().use { input ->
                        GpxParser.parse(file.name, input)
                    }
                    parsed.waypoints.forEachIndexed { idx, wpt ->
                        results += OfflinePoiIndex.fromWaypoint(
                            trackName = parsed.trackName.ifBlank { file.nameWithoutExtension },
                            waypoint = wpt,
                            index = idx,
                        )
                    }
                }
            }
        }
        OfflinePoiIndex.deduplicate(results)
    }
}

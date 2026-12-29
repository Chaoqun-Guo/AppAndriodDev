package com.gogogo.appgo.data

import android.content.Context
import com.gogogo.appgo.model.GpsTrackPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Locale

data class RouteFetchResult(
    val points: List<GpsTrackPoint>,
    val fromCache: Boolean,
    val fromLocalEngine: Boolean = false,
)

/**
 * Local disk cache for multi-mode BRouter routes (hike / bike / drive).
 * Enables instant offline reuse of previously routed corridors and graceful fallback
 * whenever the network is unavailable or the upstream BRouter host times out.
 */
object OfflineRouteCache {
    private const val DIR_NAME = "route_cache"
    private const val MAX_ENTRIES = 50

    fun buildCacheKey(waypoints: List<Pair<Double, Double>>, profile: BRouterProfile): String {
        val raw = profile.id + "|" + waypoints.joinToString(";") { (lat, lon) ->
            String.format(Locale.US, "%.4f,%.4f", lat, lon)
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    fun encodeRoute(profile: BRouterProfile, points: List<GpsTrackPoint>): String {
        val arr = JSONArray()
        points.forEach { p ->
            val pt = JSONArray().put(p.latitude).put(p.longitude)
            if (p.altitudeMeters != null && p.altitudeMeters.isFinite()) {
                pt.put(p.altitudeMeters)
            }
            arr.put(pt)
        }
        return JSONObject().apply {
            put("profile", profile.id)
            put("ts", System.currentTimeMillis())
            put("points", arr)
        }.toString()
    }

    fun decodeRoute(raw: String?): List<GpsTrackPoint> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("points") ?: return emptyList()
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val c = arr.optJSONArray(i) ?: continue
                    if (c.length() < 2) continue
                    val lat = c.optDouble(0, Double.NaN)
                    val lon = c.optDouble(1, Double.NaN)
                    val ele = if (c.length() >= 3) c.optDouble(2, Double.NaN).takeIf { it.isFinite() } else null
                    if (lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0) {
                        add(GpsTrackPoint(lat, lon, ele, 0L, null))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun get(context: Context, waypoints: List<Pair<Double, Double>>, profile: BRouterProfile): List<GpsTrackPoint>? {
        val file = cacheFile(context, waypoints, profile)
        if (!file.exists()) return null
        val pts = decodeRoute(runCatching { file.readText() }.getOrNull())
        if (pts.size < 2) return null
        runCatching { file.setLastModified(System.currentTimeMillis()) }
        return pts
    }

    fun put(context: Context, waypoints: List<Pair<Double, Double>>, profile: BRouterProfile, points: List<GpsTrackPoint>) {
        if (points.size < 2) return
        val dir = File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }
        val file = File(dir, "${buildCacheKey(waypoints, profile)}.json")
        runCatching {
            file.writeText(encodeRoute(profile, points))
            pruneIfNeeded(dir)
        }
    }

    fun countCached(context: Context): Int {
        val dir = File(context.applicationContext.filesDir, DIR_NAME)
        return if (dir.isDirectory) dir.listFiles()?.count { it.extension == "json" } ?: 0 else 0
    }

    suspend fun fetchWithCache(
        context: Context,
        waypoints: List<Pair<Double, Double>>,
        profile: BRouterProfile,
    ): Result<RouteFetchResult> = withContext(Dispatchers.IO) {
        if (waypoints.size < 2) {
            return@withContext Result.failure(IllegalArgumentException("至少需要起点和终点两个位置"))
        }
        val isOnline = MapLibreStyleRegistry.isOnlineForMaps(context)
        if (!isOnline) {
            val cached = get(context, waypoints, profile)
            if (cached != null) return@withContext Result.success(RouteFetchResult(cached, fromCache = true))
            val local = LocalBRouterEngine.computeRoute(context, waypoints, profile)
            return@withContext local.map { pts ->
                put(context, waypoints, profile, pts)
                RouteFetchResult(pts, fromCache = false, fromLocalEngine = true)
            }
        }
        val remote = BRouterClient.fetchRoute(waypoints = waypoints, profile = profile)
        remote.fold(
            onSuccess = { pts ->
                put(context, waypoints, profile, pts)
                Result.success(RouteFetchResult(pts, fromCache = false))
            },
            onFailure = { err ->
                val cached = get(context, waypoints, profile)
                if (cached != null) return@fold Result.success(RouteFetchResult(cached, fromCache = true))
                val local = LocalBRouterEngine.computeRoute(context, waypoints, profile)
                local.fold(
                    onSuccess = { pts ->
                        put(context, waypoints, profile, pts)
                        Result.success(RouteFetchResult(pts, fromCache = false, fromLocalEngine = true))
                    },
                    onFailure = { Result.failure(err) },
                )
            },
        )
    }

    /**
     * Fetches primary + alternative route candidates for user preview & confirmation.
     * Caches the primary candidate locally so it can be reused offline later.
     */
    suspend fun fetchCandidatesWithCache(
        context: Context,
        waypoints: List<Pair<Double, Double>>,
        profile: BRouterProfile,
        travelMode: com.gogogo.appgo.domain.navigation.NavTravelMode,
        maxAlternatives: Int = 3,
    ): Result<List<RouteCandidate>> = withContext(Dispatchers.IO) {
        if (waypoints.size < 2) {
            return@withContext Result.failure(IllegalArgumentException("至少需要起点和终点两个位置"))
        }
        fun toCandidate(idx: Int, pts: List<GpsTrackPoint>, fromCache: Boolean, fromLocalEngine: Boolean = false): RouteCandidate {
            val dist = BRouterClient.computePathDistanceMeters(pts)
            val gain = BRouterClient.computePathElevationGainMeters(pts)
            val eta = com.gogogo.appgo.domain.navigation.RouteProgressCalculator.estimateRemainingSeconds(
                remainingDistanceMeters = dist,
                remainingElevationGainMeters = gain,
                travelMode = travelMode,
            )
            return RouteCandidate(idx, pts, dist, gain, eta, fromCache, fromLocalEngine)
        }

        val isOnline = MapLibreStyleRegistry.isOnlineForMaps(context)
        if (!isOnline) {
            val cached = get(context, waypoints, profile)
            if (cached != null) return@withContext Result.success(listOf(toCandidate(0, cached, fromCache = true)))
            val local = LocalBRouterEngine.computeRoute(context, waypoints, profile)
            return@withContext local.map { pts ->
                put(context, waypoints, profile, pts)
                listOf(toCandidate(0, pts, fromCache = false, fromLocalEngine = true))
            }
        }

        val remote = BRouterClient.fetchAlternativePaths(waypoints, profile, maxAlternatives)
        remote.fold(
            onSuccess = { paths ->
                put(context, waypoints, profile, paths.first())
                Result.success(paths.mapIndexed { idx, pts -> toCandidate(idx, pts, fromCache = false) })
            },
            onFailure = { err ->
                val cached = get(context, waypoints, profile)
                if (cached != null) return@fold Result.success(listOf(toCandidate(0, cached, fromCache = true)))
                val local = LocalBRouterEngine.computeRoute(context, waypoints, profile)
                local.fold(
                    onSuccess = { pts ->
                        put(context, waypoints, profile, pts)
                        Result.success(listOf(toCandidate(0, pts, fromCache = false, fromLocalEngine = true)))
                    },
                    onFailure = { Result.failure(err) },
                )
            },
        )
    }

    private fun cacheFile(context: Context, waypoints: List<Pair<Double, Double>>, profile: BRouterProfile): File {
        val dir = File(context.applicationContext.filesDir, DIR_NAME)
        return File(dir, "${buildCacheKey(waypoints, profile)}.json")
    }

    private fun pruneIfNeeded(dir: File) {
        val files = dir.listFiles()?.filter { it.extension == "json" } ?: return
        if (files.size <= MAX_ENTRIES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_ENTRIES)
            .forEach { runCatching { it.delete() } }
    }
}

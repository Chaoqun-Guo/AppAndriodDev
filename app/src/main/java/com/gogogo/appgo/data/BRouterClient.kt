package com.gogogo.appgo.data

import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.model.GpsTrackPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import kotlin.math.abs

enum class BRouterProfile(val id: String, val label: String) {
    HIKING_MOUNTAIN("hiking-mountain", "徒步"),
    FASTBIKE("fastbike", "骑行"),
    CAR_FAST("car-fast", "驾车"),
    TREKKING("trekking", "郊游"),
    SHORTEST("shortest", "最短"),
}

data class RouteCandidate(
    val index: Int,
    val points: List<GpsTrackPoint>,
    val distanceMeters: Double,
    val elevationGainMeters: Double,
    val etaSeconds: Long?,
    val fromCache: Boolean = false,
    val fromLocalEngine: Boolean = false,
)

/**
 * Optional zero-key open-source trail router backed by public BRouter instances (OpenStreetMap).
 * Supports primary + alternative route candidates (`alternativeidx=0..2`) so users can compare
 * and confirm a path before entering full-screen navigation.
 */
object BRouterClient {
    private const val BASE_URL = "https://brouter.de/brouter"
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 14_000

    fun buildRequestUrl(
        waypoints: List<Pair<Double, Double>>,
        profile: BRouterProfile = BRouterProfile.HIKING_MOUNTAIN,
        alternativeIdx: Int = 0,
    ): String {
        val lonLats = waypoints.joinToString("|") { (lat, lon) ->
            String.format(Locale.US, "%.6f,%.6f", lon, lat)
        }
        val alt = alternativeIdx.coerceIn(0, 3)
        return "$BASE_URL?lonlats=$lonLats&profile=${profile.id}&alternativeidx=$alt&format=geojson"
    }

    fun parseGeoJsonTrackPoints(jsonText: String): List<GpsTrackPoint> = runCatching {
        val root = JSONObject(jsonText)
        val features = root.optJSONArray("features") ?: return emptyList()
        if (features.length() == 0) return emptyList()
        val geom = features.optJSONObject(0)?.optJSONObject("geometry") ?: return emptyList()
        val coords = geom.optJSONArray("coordinates") ?: return emptyList()
        buildList(coords.length()) {
            for (i in 0 until coords.length()) {
                val c = coords.optJSONArray(i) ?: continue
                if (c.length() < 2) continue
                val lon = c.optDouble(0, Double.NaN)
                val lat = c.optDouble(1, Double.NaN)
                val ele = if (c.length() >= 3) c.optDouble(2, Double.NaN).takeIf { it.isFinite() } else null
                if (lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0) {
                    add(
                        GpsTrackPoint(
                            latitude = lat,
                            longitude = lon,
                            altitudeMeters = ele,
                            timestampMillis = 0L,
                            speedMps = null,
                        )
                    )
                }
            }
        }
    }.getOrDefault(emptyList())

    /**
     * Filters out near-duplicate alternative routes returned by BRouter when only one unique
     * corridor exists between waypoints.
     */
    fun deduplicatePaths(rawPaths: List<List<GpsTrackPoint>>): List<List<GpsTrackPoint>> {
        val unique = mutableListOf<List<GpsTrackPoint>>()
        for (path in rawPaths) {
            if (path.size < 2) continue
            val dist = computePathDistanceMeters(path)
            val mid = path[path.size / 2]
            val duplicate = unique.any { existing ->
                val exDist = computePathDistanceMeters(existing)
                val exMid = existing[existing.size / 2]
                val midDelta = ReplayDomain.haversineMeters(mid.latitude, mid.longitude, exMid.latitude, exMid.longitude)
                abs(dist - exDist) < 15.0 && midDelta < 20.0
            }
            if (!duplicate) unique += path
        }
        return unique
    }

    fun computePathDistanceMeters(points: List<GpsTrackPoint>): Double {
        var sum = 0.0
        for (i in 1 until points.size) {
            sum += ReplayDomain.haversineMeters(
                points[i - 1].latitude, points[i - 1].longitude,
                points[i].latitude, points[i].longitude,
            )
        }
        return sum
    }

    fun computePathElevationGainMeters(points: List<GpsTrackPoint>, hysteresisMeters: Double = 2.0): Double {
        var gain = 0.0
        var anchor: Double? = null
        for (p in points) {
            val ele = p.altitudeMeters?.takeIf { it.isFinite() } ?: continue
            val prev = anchor
            if (prev == null) {
                anchor = ele
            } else {
                val delta = ele - prev
                if (abs(delta) >= hysteresisMeters) {
                    if (delta > 0.0) gain += delta
                    anchor = ele
                }
            }
        }
        return gain
    }

    suspend fun fetchRoute(
        waypoints: List<Pair<Double, Double>>,
        profile: BRouterProfile = BRouterProfile.HIKING_MOUNTAIN,
        alternativeIdx: Int = 0,
    ): Result<List<GpsTrackPoint>> = withContext(Dispatchers.IO) {
        if (waypoints.size < 2) {
            return@withContext Result.failure(IllegalArgumentException("至少需要起点和终点两个坐标"))
        }
        runCatching {
            val conn = (URL(buildRequestUrl(waypoints, profile, alternativeIdx)).openConnection() as HttpsURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", MapLibreStyleRegistry.TILE_USER_AGENT)
            }
            try {
                if (conn.responseCode !in 200..299) {
                    error("BRouter 算路响应异常: HTTP ${conn.responseCode}")
                }
                val body = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use {
                    it.readText()
                }
                val pts = parseGeoJsonTrackPoints(body)
                if (pts.size < 2) error("未找到可用步道路径，可尝试地图手动划线规划")
                pts
            } finally {
                conn.disconnect()
            }
        }
    }

    /**
     * Fetches up to [maxAlternatives] route candidates in parallel (`alternativeidx = 0..n-1`)
     * and removes duplicate paths.
     */
    suspend fun fetchAlternativePaths(
        waypoints: List<Pair<Double, Double>>,
        profile: BRouterProfile = BRouterProfile.HIKING_MOUNTAIN,
        maxAlternatives: Int = 3,
    ): Result<List<List<GpsTrackPoint>>> = coroutineScope {
        if (waypoints.size < 2) {
            return@coroutineScope Result.failure(IllegalArgumentException("至少需要起点和终点两个坐标"))
        }
        val count = maxAlternatives.coerceIn(1, 3)
        val results = (0 until count).map { idx ->
            async(Dispatchers.IO) { fetchRoute(waypoints, profile, alternativeIdx = idx) }
        }.awaitAll()
        val successes = results.mapNotNull { it.getOrNull() }
        val unique = deduplicatePaths(successes)
        if (unique.isNotEmpty()) {
            Result.success(unique)
        } else {
            val firstErr = results.firstNotNullOfOrNull { it.exceptionOrNull() }
            Result.failure(firstErr ?: IllegalStateException("未找到可用路线"))
        }
    }
}

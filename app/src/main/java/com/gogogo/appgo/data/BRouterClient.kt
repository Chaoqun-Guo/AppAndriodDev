package com.gogogo.appgo.data

import com.gogogo.appgo.model.GpsTrackPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

enum class BRouterProfile(val id: String, val label: String) {
    HIKING_MOUNTAIN("hiking-mountain", "徒步"),
    FASTBIKE("fastbike", "骑行"),
    CAR_FAST("car-fast", "驾车"),
    TREKKING("trekking", "郊游"),
    SHORTEST("shortest", "最短"),
}

/**
 * Optional zero-key open-source trail router backed by public BRouter instances (OpenStreetMap).
 * Converts GeoJSON route responses straight into local [GpsTrackPoint] lists so planned hikes
 * can be saved as GPX and navigated 100% offline.
 */
object BRouterClient {
    private const val BASE_URL = "https://brouter.de/brouter"
    private const val CONNECT_TIMEOUT_MS = 7_000
    private const val READ_TIMEOUT_MS = 10_000

    fun buildRequestUrl(
        waypoints: List<Pair<Double, Double>>,
        profile: BRouterProfile = BRouterProfile.HIKING_MOUNTAIN,
    ): String {
        val lonLats = waypoints.joinToString("|") { (lat, lon) ->
            String.format(Locale.US, "%.6f,%.6f", lon, lat)
        }
        return "$BASE_URL?lonlats=$lonLats&profile=${profile.id}&alternativeidx=0&format=geojson"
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

    suspend fun fetchRoute(
        waypoints: List<Pair<Double, Double>>,
        profile: BRouterProfile = BRouterProfile.HIKING_MOUNTAIN,
    ): Result<List<GpsTrackPoint>> = withContext(Dispatchers.IO) {
        if (waypoints.size < 2) {
            return@withContext Result.failure(IllegalArgumentException("至少需要起点和终点两个坐标"))
        }
        runCatching {
            val conn = (URL(buildRequestUrl(waypoints, profile)).openConnection() as HttpsURLConnection).apply {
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
}

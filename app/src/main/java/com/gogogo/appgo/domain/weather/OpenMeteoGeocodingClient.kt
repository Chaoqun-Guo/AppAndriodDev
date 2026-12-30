package com.gogogo.appgo.domain.weather

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import javax.net.ssl.HttpsURLConnection

data class WeatherLocationResult(
    val id: Long,
    val name: String,
    val adminRegion: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    val elevationMeters: Double?,
) {
    val displaySubtitle: String
        get() = listOf(adminRegion, country).filter { it.isNotBlank() }.joinToString(" · ")
}

/**
 * Open-source geocoding search via Open-Meteo (no API key, open stack).
 */
object OpenMeteoGeocodingClient {
    private const val BASE_URL = "https://geocoding-api.open-meteo.com/v1/search"
    private const val TIMEOUT_MS = 8_000

    suspend fun search(query: String, limit: Int = 10): Result<List<WeatherLocationResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = query.trim()
                if (trimmed.length < 2) return@runCatching emptyList()
                val encoded = URLEncoder.encode(trimmed, "UTF-8")
                val urlStr = "$BASE_URL?name=$encoded&count=${limit.coerceIn(1, 20)}&language=zh&format=json"
                val conn = (URL(urlStr).openConnection() as HttpsURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", com.gogogo.appgo.data.MapLibreStyleRegistry.TILE_USER_AGENT)
                }
                try {
                    if (conn.responseCode !in 200..299) {
                        error("地点查询失败: HTTP ${conn.responseCode}")
                    }
                    val body = BufferedReader(
                        InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)
                    ).use { it.readText() }
                    parseSearchJson(body)
                } finally {
                    conn.disconnect()
                }
            }
        }

    fun parseSearchJson(jsonText: String): List<WeatherLocationResult> {
        val root = JSONObject(jsonText)
        val results = root.optJSONArray("results") ?: return emptyList()
        return buildList {
            for (i in 0 until results.length()) {
                val o = results.optJSONObject(i) ?: continue
                val id = o.optLong("id", i.toLong())
                val name = o.optString("name", "").trim()
                val lat = o.optDouble("latitude", Double.NaN)
                val lon = o.optDouble("longitude", Double.NaN)
                if (name.isBlank() || !lat.isFinite() || !lon.isFinite()) continue
                val admin = listOf(o.optString("admin2", ""), o.optString("admin1", ""))
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(" ")
                val ele = if (o.has("elevation") && !o.isNull("elevation")) {
                    o.optDouble("elevation", Double.NaN).takeIf { it.isFinite() }
                } else null
                add(
                    WeatherLocationResult(
                        id = id,
                        name = name,
                        adminRegion = admin,
                        country = o.optString("country", ""),
                        latitude = lat,
                        longitude = lon,
                        elevationMeters = ele,
                    )
                )
            }
        }
    }
}

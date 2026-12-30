package com.gogogo.appgo.domain.weather

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

/**
 * Lightweight open-source elevation lookup backed by Open-Meteo Elevation API (Copernicus 90m DEM).
 * Free, no API key required, zero third-party commercial SDKs.
 */
object OpenMeteoElevationClient {

    fun buildRequestUrl(latitude: Double, longitude: Double): String =
        String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/elevation?latitude=%.5f&longitude=%.5f",
            latitude,
            longitude,
        )

    fun buildBatchRequestUrl(points: List<Pair<Double, Double>>): String {
        val lats = points.joinToString(",") { String.format(Locale.US, "%.5f", it.first) }
        val lons = points.joinToString(",") { String.format(Locale.US, "%.5f", it.second) }
        return "https://api.open-meteo.com/v1/elevation?latitude=$lats&longitude=$lons"
    }

    fun parseElevationJson(jsonText: String): Double? = parseElevationListJson(jsonText).firstOrNull()

    fun parseElevationListJson(jsonText: String): List<Double?> = runCatching {
        val obj = JSONObject(jsonText)
        val arr = obj.optJSONArray("elevation") ?: return emptyList()
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                if (arr.isNull(i)) add(null)
                else add(arr.optDouble(i, Double.NaN).takeIf { it.isFinite() })
            }
        }
    }.getOrDefault(emptyList())

    suspend fun fetchElevationMeters(latitude: Double, longitude: Double): Double? =
        fetchElevationsMeters(listOf(latitude to longitude)).firstOrNull()

    suspend fun fetchElevationsMeters(points: List<Pair<Double, Double>>): List<Double?> =
        withContext(Dispatchers.IO) {
            if (points.isEmpty()) return@withContext emptyList()
            val out = MutableList<Double?>(points.size) { null }
            val chunkSize = 80
            var offset = 0
            while (offset < points.size) {
                val end = (offset + chunkSize).coerceAtMost(points.size)
                val slice = points.subList(offset, end)
                val fetched = runCatching {
                    val conn = (URL(buildBatchRequestUrl(slice)).openConnection() as HttpsURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 7000
                        readTimeout = 7000
                        setRequestProperty("Accept", "application/json")
                        setRequestProperty("User-Agent", com.gogogo.appgo.data.MapLibreStyleRegistry.TILE_USER_AGENT)
                    }
                    try {
                        if (conn.responseCode !in 200..299) return@runCatching emptyList()
                        val body = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use {
                            it.readText()
                        }
                        parseElevationListJson(body)
                    } finally {
                        conn.disconnect()
                    }
                }.getOrDefault(emptyList())
                for (i in fetched.indices) {
                    if (offset + i < out.size) out[offset + i] = fetched[i]
                }
                offset = end
            }
            out
        }
}

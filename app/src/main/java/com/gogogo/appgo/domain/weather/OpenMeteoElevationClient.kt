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
 * Free, no API key required, zero Chinese commercial SDKs.
 */
object OpenMeteoElevationClient {

    fun buildRequestUrl(latitude: Double, longitude: Double): String =
        String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/elevation?latitude=%.5f&longitude=%.5f",
            latitude,
            longitude,
        )

    fun parseElevationJson(jsonText: String): Double? = runCatching {
        val obj = JSONObject(jsonText)
        val arr = obj.optJSONArray("elevation") ?: return null
        if (arr.length() == 0 || arr.isNull(0)) return null
        arr.optDouble(0, Double.NaN).takeIf { it.isFinite() }
    }.getOrNull()

    suspend fun fetchElevationMeters(latitude: Double, longitude: Double): Double? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(buildRequestUrl(latitude, longitude)).openConnection() as HttpsURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode !in 200..299) return@withContext null
                val body = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use {
                    it.readText()
                }
                parseElevationJson(body)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}

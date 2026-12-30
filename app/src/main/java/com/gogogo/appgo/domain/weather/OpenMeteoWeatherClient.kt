package com.gogogo.appgo.domain.weather

import com.gogogo.appgo.model.WeatherDailyForecast
import com.gogogo.appgo.model.WeatherHourlyPoint
import com.gogogo.appgo.model.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

data class WeatherFetchResult(
    val snapshot: WeatherSnapshot,
    val forecast3d: List<WeatherDailyForecast>,
    val forecast7d: List<WeatherDailyForecast> = forecast3d,
    val hourly24h: List<WeatherHourlyPoint> = emptyList(),
)

data class OutdoorWeatherAdvisory(
    val level: String, // "DANGER", "WARN", "SAFE"
    val title: String,
    val detail: String,
)

data class DaylightCountdown(
    val label: String,
    val isApproachingSunset: Boolean,
)

/**
 * Fetches real outdoor weather from Open-Meteo (open-source European service,
 * no API key required, no regional/proprietary SDK dependency).
 */
object OpenMeteoWeatherClient {

    private const val BASE_URL = "https://api.open-meteo.com/v1/forecast"
    private const val TIMEOUT_MS = 10_000

    suspend fun fetchWeather(
        latitude: Double,
        longitude: Double,
        nowMillis: Long = System.currentTimeMillis(),
    ): Result<WeatherFetchResult> = withContext(Dispatchers.IO) {
        runCatching {
            val urlStr = buildRequestUrl(latitude, longitude)
            val connection = (URL(urlStr).openConnection() as HttpsURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", com.gogogo.appgo.data.MapLibreStyleRegistry.TILE_USER_AGENT)
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    error("天气服务响应异常: HTTP $code")
                }
                val body = BufferedReader(
                    InputStreamReader(connection.inputStream, StandardCharsets.UTF_8)
                ).use { it.readText() }
                parseForecastJson(body, nowMillis)
            } finally {
                connection.disconnect()
            }
        }
    }

    fun buildRequestUrl(latitude: Double, longitude: Double): String {
        val lat = String.format(Locale.US, "%.5f", latitude)
        val lon = String.format(Locale.US, "%.5f", longitude)
        return "$BASE_URL?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,precipitation," +
            "surface_pressure,pressure_msl,cloud_cover,wind_speed_10m,wind_direction_10m," +
            "wind_gusts_10m,uv_index,visibility,dew_point_2m,weather_code" +
            "&hourly=temperature_2m,precipitation_probability,wind_speed_10m,weather_code" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min," +
            "apparent_temperature_max,apparent_temperature_min,precipitation_sum," +
            "precipitation_probability_max,precipitation_hours,uv_index_max," +
            "wind_speed_10m_max,wind_gusts_10m_max,wind_direction_10m_dominant," +
            "sunrise,sunset,daylight_duration,sunshine_duration" +
            "&wind_speed_unit=ms&timezone=auto&forecast_days=8"
    }

    fun parseForecastJson(jsonText: String, nowMillis: Long = System.currentTimeMillis()): WeatherFetchResult {
        val root = JSONObject(jsonText)
        val current = root.optJSONObject("current") ?: error("天气响应缺少 current 数据")
        val daily = root.optJSONObject("daily")
        val hourly = root.optJSONObject("hourly")

        val sunriseToday = daily?.optJSONArray("sunrise")?.optTimeHHmm(0) ?: "--"
        val sunsetToday = daily?.optJSONArray("sunset")?.optTimeHHmm(0) ?: "--"
        val currentWmo = current.optIntOrNull("weather_code")
        val currentLabel = currentWmo?.let { wmoCodeToLabel(it) }

        val snapshot = WeatherSnapshot(
            source = if (!currentLabel.isNullOrBlank() && currentLabel != "未知") {
                "Open-Meteo · $currentLabel"
            } else {
                "Open-Meteo 实时天气"
            },
            temperatureC = current.optFloatOrNull("temperature_2m"),
            feelsLikeC = current.optFloatOrNull("apparent_temperature"),
            precipitationMm = current.optFloatOrNull("precipitation"),
            humidityPercent = current.optIntOrNull("relative_humidity_2m"),
            pressureHpa = current.optFloatOrNull("surface_pressure"),
            seaLevelPressureHpa = current.optFloatOrNull("pressure_msl"),
            windSpeedMs = current.optFloatOrNull("wind_speed_10m"),
            windGustMs = current.optFloatOrNull("wind_gusts_10m"),
            windDirectionDegree = current.optIntOrNull("wind_direction_10m"),
            uvIndex = current.optFloatOrNull("uv_index"),
            visibilityKm = current.optFloatOrNull("visibility")?.div(1000f),
            cloudCoverPercent = current.optIntOrNull("cloud_cover"),
            dewPointC = current.optFloatOrNull("dew_point_2m"),
            sunriseTimeText = sunriseToday,
            sunsetTimeText = sunsetToday,
            updateTimeMillis = nowMillis,
        )

        val forecast7d = buildList {
            if (daily != null) {
                val dates = daily.optJSONArray("time")
                val codes = daily.optJSONArray("weather_code")
                val mins = daily.optJSONArray("temperature_2m_min")
                val maxs = daily.optJSONArray("temperature_2m_max")
                val appMins = daily.optJSONArray("apparent_temperature_min")
                val appMaxs = daily.optJSONArray("apparent_temperature_max")
                val rains = daily.optJSONArray("precipitation_sum")
                val rainProbs = daily.optJSONArray("precipitation_probability_max")
                val rainHours = daily.optJSONArray("precipitation_hours")
                val uvs = daily.optJSONArray("uv_index_max")
                val winds = daily.optJSONArray("wind_speed_10m_max")
                val gusts = daily.optJSONArray("wind_gusts_10m_max")
                val dirs = daily.optJSONArray("wind_direction_10m_dominant")
                val sunrises = daily.optJSONArray("sunrise")
                val sunsets = daily.optJSONArray("sunset")
                val daylights = daily.optJSONArray("daylight_duration")
                val sunshines = daily.optJSONArray("sunshine_duration")
                val totalDays = dates?.length() ?: 0
                val fallbackVisibility = snapshot.visibilityKm ?: 0f
                for (i in 1 until minOf(totalDays, 8)) {
                    val dateText = dates?.optString(i).orEmpty()
                    if (dateText.isBlank()) continue
                    val wmoCode = codes?.optInt(i, -1) ?: -1
                    add(
                        WeatherDailyForecast(
                            dateText = dateText,
                            weatherLabel = wmoCodeToLabel(wmoCode),
                            minTempC = mins?.optFloatOrNull(i) ?: Float.NaN,
                            maxTempC = maxs?.optFloatOrNull(i) ?: Float.NaN,
                            precipitationMm = rains?.optFloatOrNull(i) ?: 0f,
                            precipProbabilityPercent = rainProbs?.optIntOrNull(i),
                            windSpeedMs = winds?.optFloatOrNull(i) ?: 0f,
                            windDirectionDegree = dirs?.optIntOrNull(i),
                            windGustMs = gusts?.optFloatOrNull(i) ?: 0f,
                            visibilityKm = fallbackVisibility,
                            uvIndexMax = uvs?.optFloatOrNull(i),
                            sunriseTimeText = sunrises?.optTimeHHmm(i) ?: "--",
                            sunsetTimeText = sunsets?.optTimeHHmm(i) ?: "--",
                            apparentTempMaxC = appMaxs?.optFloatOrNull(i),
                            apparentTempMinC = appMins?.optFloatOrNull(i),
                            daylightDurationSeconds = daylights?.optFloatOrNull(i),
                            sunshineDurationSeconds = sunshines?.optFloatOrNull(i),
                            precipitationHours = rainHours?.optFloatOrNull(i),
                        )
                    )
                }
            }
        }

        val hourly24h = buildList {
            if (hourly != null) {
                val times = hourly.optJSONArray("time")
                val temps = hourly.optJSONArray("temperature_2m")
                val probs = hourly.optJSONArray("precipitation_probability")
                val winds = hourly.optJSONArray("wind_speed_10m")
                val codes = hourly.optJSONArray("weather_code")
                val total = times?.length() ?: 0
                val currentHourPrefix = current.optString("time", "").take(13)
                var startIdx = 0
                if (currentHourPrefix.length == 13) {
                    for (i in 0 until total) {
                        if (times?.optString(i).orEmpty().startsWith(currentHourPrefix)) {
                            startIdx = i
                            break
                        }
                    }
                }
                for (i in startIdx until minOf(total, startIdx + 24)) {
                    val timeLabel = times?.optTimeHHmm(i) ?: continue
                    val wmo = codes?.optInt(i, -1) ?: -1
                    add(
                        WeatherHourlyPoint(
                            timeText = timeLabel,
                            temperatureC = temps?.optFloatOrNull(i),
                            precipProbabilityPercent = probs?.optIntOrNull(i),
                            windSpeedMs = winds?.optFloatOrNull(i),
                            weatherCode = wmo,
                            weatherLabel = wmoCodeToLabel(wmo),
                        )
                    )
                }
            }
        }

        return WeatherFetchResult(
            snapshot = snapshot,
            forecast3d = forecast7d.take(3),
            forecast7d = forecast7d,
            hourly24h = hourly24h,
        )
    }

    fun buildOutdoorAdvice(
        snapshot: WeatherSnapshot,
        hourly24h: List<WeatherHourlyPoint>,
        useImperial: Boolean = false,
    ): List<OutdoorWeatherAdvisory> = buildList {
        val wind = snapshot.windSpeedMs ?: 0f
        val gust = snapshot.windGustMs ?: 0f
        val temp = snapshot.temperatureC
        val uv = snapshot.uvIndex ?: 0f
        val vis = snapshot.visibilityKm
        val next6hRainProb = hourly24h.take(6).mapNotNull { it.precipProbabilityPercent }.maxOrNull() ?: 0
        val hasThunder = hourly24h.take(12).any { it.weatherCode in listOf(95, 96, 99) }

        if (hasThunder) {
            add(OutdoorWeatherAdvisory("DANGER", "雷暴风险", "未来 12 小时内可能出现雷暴，切勿在山脊、孤树或开阔高处停留。"))
        }
        if (wind >= 10.8f || gust >= 15f) {
            add(OutdoorWeatherAdvisory("DANGER", "强风警示", "风力较强，高海拔垭口注意失温与侧风风险，加固帐篷风绳。"))
        } else if (wind >= 5.5f) {
            add(OutdoorWeatherAdvisory("WARN", "阵风注意", "体感风寒明显，建议携带防风外层。"))
        }
        if (next6hRainProb >= 60) {
            add(OutdoorWeatherAdvisory("WARN", "降水概率高", "未来 6 小时降水概率 ${next6hRainProb}%，请备雨具并避开低洼溪谷。"))
        }
        if (temp != null && temp <= 2f) {
            val tempStr = if (useImperial) "${"%.1f".format(Locale.US, temp * 9f / 5f + 32f)}°F"
            else "${"%.1f".format(Locale.US, temp)}°C"
            add(OutdoorWeatherAdvisory("WARN", "低温防失温", "当前气温较低（$tempStr），注意保暖与干燥内层。"))
        } else if (temp != null && temp >= 33f) {
            add(OutdoorWeatherAdvisory("WARN", "高温补水", "当前气温较高，增加电解质与饮水补给频率。"))
        }
        if (uv >= 7f) {
            add(OutdoorWeatherAdvisory("WARN", "强紫外线", "UV ${"%.1f".format(Locale.US, uv)}，建议防晒霜、遮阳帽与墨镜。"))
        }
        if (vis != null && vis < 2.0f) {
            val visStr = if (useImperial) "${"%.1f".format(Locale.US, vis / 1.609344)} mi"
            else "${"%.1f".format(Locale.US, vis)} km"
            add(OutdoorWeatherAdvisory("WARN", "能见度偏低", "能见度仅 $visStr，建议开启离线轨迹导航防迷路。"))
        }
        if (isEmpty()) {
            add(OutdoorWeatherAdvisory("SAFE", "适宜户外", "当前气象条件总体平稳，出行仍请留意山地局地变化。"))
        }
    }

    fun wmoCodeToLabel(code: Int): String = when (code) {
        0 -> "晴"
        1 -> "大部晴朗"
        2 -> "多云"
        3 -> "阴"
        45, 48 -> "雾"
        51, 53, 55 -> "毛毛雨"
        56, 57 -> "冻毛毛雨"
        61 -> "小雨"
        63 -> "中雨"
        65 -> "大雨"
        66, 67 -> "冻雨"
        71 -> "小雪"
        73 -> "中雪"
        75, 77 -> "大雪"
        80, 81, 82 -> "阵雨"
        85, 86 -> "阵雪"
        95 -> "雷阵雨"
        96, 99 -> "雷暴伴冰雹"
        else -> "未知"
    }

    private fun JSONObject.optFloatOrNull(key: String): Float? {
        if (!has(key) || isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        return if (v.isFinite()) v.toFloat() else null
    }

    private fun JSONObject.optIntOrNull(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        return if (v.isFinite()) v.toInt() else null
    }

    private fun JSONArray.optFloatOrNull(index: Int): Float? {
        if (index < 0 || index >= length() || isNull(index)) return null
        val v = optDouble(index, Double.NaN)
        return if (v.isFinite()) v.toFloat() else null
    }

    private fun JSONArray.optIntOrNull(index: Int): Int? {
        if (index < 0 || index >= length() || isNull(index)) return null
        val v = optDouble(index, Double.NaN)
        return if (v.isFinite()) v.toInt() else null
    }

    /**
     * Computes remaining daylight relative to [nowMinutesOfDay] (0..1439) for outdoor safety checks.
     */
    fun computeRemainingDaylight(
        sunriseHHmm: String,
        sunsetHHmm: String,
        nowMinutesOfDay: Int,
    ): DaylightCountdown? {
        val sr = parseHHmmMinutes(sunriseHHmm) ?: return null
        val ss = parseHHmmMinutes(sunsetHHmm) ?: return null
        if (ss <= sr) return null
        val now = nowMinutesOfDay.coerceIn(0, 1439)
        return when {
            now < sr -> {
                val mins = sr - now
                DaylightCountdown("距日出 ${formatHm(mins)}", isApproachingSunset = false)
            }
            now < ss -> {
                val mins = ss - now
                DaylightCountdown("距日落 ${formatHm(mins)}", isApproachingSunset = mins <= 60)
            }
            else -> DaylightCountdown("已日落", isApproachingSunset = true)
        }
    }

    private fun parseHHmmMinutes(raw: String): Int? {
        val parts = raw.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    private fun formatHm(totalMinutes: Int): String {
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    private fun JSONArray.optTimeHHmm(index: Int): String? {
        if (index < 0 || index >= length() || isNull(index)) return null
        val raw = optString(index).trim()
        val tIndex = raw.indexOf('T')
        return if (tIndex >= 0 && raw.length >= tIndex + 6) {
            raw.substring(tIndex + 1, tIndex + 6)
        } else {
            raw.takeIf { it.isNotBlank() }
        }
    }
}

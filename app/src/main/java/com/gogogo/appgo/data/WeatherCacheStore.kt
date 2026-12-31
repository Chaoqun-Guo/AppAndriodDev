package com.gogogo.appgo.data

import androidx.core.content.edit
import android.content.Context
import com.gogogo.appgo.model.FavoriteWeatherLocation
import com.gogogo.appgo.model.RegionWeatherEntry
import com.gogogo.appgo.model.WeatherDailyForecast
import com.gogogo.appgo.model.WeatherHourlyPoint
import com.gogogo.appgo.model.WeatherSnapshot
import org.json.JSONArray
import org.json.JSONObject

data class CachedCurrentWeather(
    val snapshot: WeatherSnapshot,
    val hourly24h: List<WeatherHourlyPoint>,
    val forecast7d: List<WeatherDailyForecast>,
)

/**
 * Lightweight SharedPreferences JSON cache for current location, favorite locations,
 * and downloaded offline-map region weather, ensuring forecasts remain available
 * completely offline in the backcountry.
 */
class WeatherCacheStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("region_weather_cache", Context.MODE_PRIVATE)

    fun saveCurrent(
        snapshot: WeatherSnapshot,
        hourly24h: List<WeatherHourlyPoint>,
        forecast7d: List<WeatherDailyForecast>,
    ) {
        val obj = JSONObject().apply {
            put("snapshot", encodeSnapshot(snapshot))
            put("hourly24h", encodeHourly(hourly24h))
            put("forecast7d", encodeDaily(forecast7d))
        }
        prefs.edit { putString(KEY_CURRENT, obj.toString()) }
    }

    fun loadCurrent(): CachedCurrentWeather? {
        val raw = prefs.getString(KEY_CURRENT, null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            val snap = decodeSnapshot(o.optJSONObject("snapshot"))
            if (snap.updateTimeMillis <= 0L) return@runCatching null
            CachedCurrentWeather(
                snapshot = snap,
                hourly24h = decodeHourly(o.optJSONArray("hourly24h")),
                forecast7d = decodeDaily(o.optJSONArray("forecast7d")),
            )
        }.onFailure { err ->
            AppLogger.warn("WeatherCache", "Failed to decode cached current weather", err)
        }.getOrNull()
    }

    fun saveAll(entries: List<RegionWeatherEntry>) {
        val arr = JSONArray()
        entries.forEach { e -> arr.put(encodeEntry(e)) }
        prefs.edit { putString(KEY_REGIONS, arr.toString()) }
    }

    fun loadAll(): Map<Long, RegionWeatherEntry> {
        val raw = prefs.getString(KEY_REGIONS, null) ?: return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            buildMap {
                for (i in 0 until arr.length()) {
                    val entry = decodeEntry(arr.optJSONObject(i) ?: continue) ?: continue
                    put(entry.regionId, entry)
                }
            }
        }.onFailure { err ->
            AppLogger.warn("WeatherCache", "Failed to decode region weather cache", err)
        }.getOrDefault(emptyMap())
    }

    fun saveFavorites(favorites: List<FavoriteWeatherLocation>) {
        val arr = JSONArray()
        favorites.forEach { fav ->
            arr.put(JSONObject().apply {
                put("id", fav.id)
                put("name", fav.name)
                put("subtitle", fav.subtitle)
                put("latitude", fav.latitude)
                put("longitude", fav.longitude)
                fav.elevationMeters?.let { put("elevationMeters", it) }
                put("snapshot", encodeSnapshot(fav.snapshot))
                put("hourly24h", encodeHourly(fav.hourly24h))
                put("forecast7d", encodeDaily(fav.forecast7d))
            })
        }
        prefs.edit { putString(KEY_FAVORITES, arr.toString()) }
    }

    fun loadFavorites(): List<FavoriteWeatherLocation> {
        val raw = prefs.getString(KEY_FAVORITES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optLong("id", -1L)
                    if (id < 0L) continue
                    val ele = if (o.has("elevationMeters") && !o.isNull("elevationMeters")) {
                        o.optDouble("elevationMeters", Double.NaN).takeIf { it.isFinite() }
                    } else null
                    add(
                        FavoriteWeatherLocation(
                            id = id,
                            name = o.optString("name", "收藏地点"),
                            subtitle = o.optString("subtitle", ""),
                            latitude = o.optDouble("latitude", 0.0),
                            longitude = o.optDouble("longitude", 0.0),
                            elevationMeters = ele,
                            snapshot = decodeSnapshot(o.optJSONObject("snapshot")),
                            hourly24h = decodeHourly(o.optJSONArray("hourly24h")),
                            forecast7d = decodeDaily(o.optJSONArray("forecast7d")),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeEntry(entry: RegionWeatherEntry): JSONObject = JSONObject().apply {
        put("regionId", entry.regionId)
        put("regionName", entry.regionName)
        put("latitude", entry.latitude)
        put("longitude", entry.longitude)
        put("snapshot", encodeSnapshot(entry.snapshot))
        put("hourly24h", JSONArray().apply {
            entry.hourly24h.forEach { h ->
                put(JSONObject().apply {
                    put("timeText", h.timeText)
                    h.temperatureC?.let { put("temperatureC", it.toDouble()) }
                    h.precipProbabilityPercent?.let { put("precipProbabilityPercent", it) }
                    h.windSpeedMs?.let { put("windSpeedMs", it.toDouble()) }
                    put("weatherCode", h.weatherCode)
                    put("weatherLabel", h.weatherLabel)
                })
            }
        })
        put("forecast7d", JSONArray().apply {
            entry.forecast7d.forEach { d ->
                put(JSONObject().apply {
                    put("dateText", d.dateText)
                    put("weatherLabel", d.weatherLabel)
                    if (d.minTempC.isFinite()) put("minTempC", d.minTempC.toDouble())
                    if (d.maxTempC.isFinite()) put("maxTempC", d.maxTempC.toDouble())
                    put("precipitationMm", d.precipitationMm.toDouble())
                    d.precipProbabilityPercent?.let { put("precipProbabilityPercent", it) }
                    put("windSpeedMs", d.windSpeedMs.toDouble())
                    d.windDirectionDegree?.let { put("windDirectionDegree", it) }
                    put("windGustMs", d.windGustMs.toDouble())
                    put("visibilityKm", d.visibilityKm.toDouble())
                    d.uvIndexMax?.let { put("uvIndexMax", it.toDouble()) }
                    put("sunriseTimeText", d.sunriseTimeText)
                    put("sunsetTimeText", d.sunsetTimeText)
                    d.apparentTempMaxC?.let { put("apparentTempMaxC", it.toDouble()) }
                    d.apparentTempMinC?.let { put("apparentTempMinC", it.toDouble()) }
                    d.daylightDurationSeconds?.let { put("daylightDurationSeconds", it.toDouble()) }
                    d.sunshineDurationSeconds?.let { put("sunshineDurationSeconds", it.toDouble()) }
                    d.precipitationHours?.let { put("precipitationHours", it.toDouble()) }
                })
            }
        })
    }

    private fun encodeSnapshot(s: WeatherSnapshot): JSONObject = JSONObject().apply {
        put("source", s.source)
        s.temperatureC?.let { put("temperatureC", it.toDouble()) }
        s.feelsLikeC?.let { put("feelsLikeC", it.toDouble()) }
        s.precipitationMm?.let { put("precipitationMm", it.toDouble()) }
        s.humidityPercent?.let { put("humidityPercent", it) }
        s.pressureHpa?.let { put("pressureHpa", it.toDouble()) }
        s.seaLevelPressureHpa?.let { put("seaLevelPressureHpa", it.toDouble()) }
        s.windSpeedMs?.let { put("windSpeedMs", it.toDouble()) }
        s.windGustMs?.let { put("windGustMs", it.toDouble()) }
        s.windDirectionDegree?.let { put("windDirectionDegree", it) }
        s.uvIndex?.let { put("uvIndex", it.toDouble()) }
        s.visibilityKm?.let { put("visibilityKm", it.toDouble()) }
        s.cloudCoverPercent?.let { put("cloudCoverPercent", it) }
        s.dewPointC?.let { put("dewPointC", it.toDouble()) }
        put("sunriseTimeText", s.sunriseTimeText)
        put("sunsetTimeText", s.sunsetTimeText)
        put("updateTimeMillis", s.updateTimeMillis)
    }

    private fun decodeEntry(o: JSONObject): RegionWeatherEntry? {
        val id = o.optLong("regionId", -1L)
        if (id < 0L) return null
        val snapObj = o.optJSONObject("snapshot") ?: JSONObject()
        val snapshot = WeatherSnapshot(
            source = snapObj.optString("source", "离线缓存"),
            temperatureC = snapObj.optFloatOrNull("temperatureC"),
            feelsLikeC = snapObj.optFloatOrNull("feelsLikeC"),
            precipitationMm = snapObj.optFloatOrNull("precipitationMm"),
            humidityPercent = snapObj.optIntOrNull("humidityPercent"),
            pressureHpa = snapObj.optFloatOrNull("pressureHpa"),
            seaLevelPressureHpa = snapObj.optFloatOrNull("seaLevelPressureHpa"),
            windSpeedMs = snapObj.optFloatOrNull("windSpeedMs"),
            windGustMs = snapObj.optFloatOrNull("windGustMs"),
            windDirectionDegree = snapObj.optIntOrNull("windDirectionDegree"),
            uvIndex = snapObj.optFloatOrNull("uvIndex"),
            visibilityKm = snapObj.optFloatOrNull("visibilityKm"),
            cloudCoverPercent = snapObj.optIntOrNull("cloudCoverPercent"),
            dewPointC = snapObj.optFloatOrNull("dewPointC"),
            sunriseTimeText = snapObj.optString("sunriseTimeText", "--"),
            sunsetTimeText = snapObj.optString("sunsetTimeText", "--"),
            updateTimeMillis = snapObj.optLong("updateTimeMillis", 0L),
        )
        val hourlyArr = o.optJSONArray("hourly24h") ?: JSONArray()
        val hourly = buildList {
            for (i in 0 until hourlyArr.length()) {
                val h = hourlyArr.optJSONObject(i) ?: continue
                add(
                    WeatherHourlyPoint(
                        timeText = h.optString("timeText", ""),
                        temperatureC = h.optFloatOrNull("temperatureC"),
                        precipProbabilityPercent = h.optIntOrNull("precipProbabilityPercent"),
                        windSpeedMs = h.optFloatOrNull("windSpeedMs"),
                        weatherCode = h.optInt("weatherCode", -1),
                        weatherLabel = h.optString("weatherLabel", ""),
                    )
                )
            }
        }
        val dailyArr = o.optJSONArray("forecast7d") ?: JSONArray()
        val forecast = buildList {
            for (i in 0 until dailyArr.length()) {
                val d = dailyArr.optJSONObject(i) ?: continue
                add(
                    WeatherDailyForecast(
                        dateText = d.optString("dateText", ""),
                        weatherLabel = d.optString("weatherLabel", ""),
                        minTempC = d.optFloatOrNull("minTempC") ?: Float.NaN,
                        maxTempC = d.optFloatOrNull("maxTempC") ?: Float.NaN,
                        precipitationMm = d.optFloatOrNull("precipitationMm") ?: 0f,
                        precipProbabilityPercent = d.optIntOrNull("precipProbabilityPercent"),
                        windSpeedMs = d.optFloatOrNull("windSpeedMs") ?: 0f,
                        windDirectionDegree = d.optIntOrNull("windDirectionDegree"),
                        windGustMs = d.optFloatOrNull("windGustMs") ?: 0f,
                        visibilityKm = d.optFloatOrNull("visibilityKm") ?: 0f,
                        uvIndexMax = d.optFloatOrNull("uvIndexMax"),
                        sunriseTimeText = d.optString("sunriseTimeText", "--"),
                        sunsetTimeText = d.optString("sunsetTimeText", "--"),
                        apparentTempMaxC = d.optFloatOrNull("apparentTempMaxC"),
                        apparentTempMinC = d.optFloatOrNull("apparentTempMinC"),
                        daylightDurationSeconds = d.optFloatOrNull("daylightDurationSeconds"),
                        sunshineDurationSeconds = d.optFloatOrNull("sunshineDurationSeconds"),
                        precipitationHours = d.optFloatOrNull("precipitationHours"),
                    )
                )
            }
        }
        return RegionWeatherEntry(
            regionId = id,
            regionName = o.optString("regionName", "离线区域"),
            latitude = o.optDouble("latitude", 0.0),
            longitude = o.optDouble("longitude", 0.0),
            snapshot = snapshot,
            hourly24h = hourly,
            forecast7d = forecast,
        )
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

    private fun encodeHourly(list: List<WeatherHourlyPoint>): JSONArray = JSONArray().apply {
        list.forEach { h ->
            put(JSONObject().apply {
                put("timeText", h.timeText)
                h.temperatureC?.let { put("temperatureC", it.toDouble()) }
                h.precipProbabilityPercent?.let { put("precipProbabilityPercent", it) }
                h.windSpeedMs?.let { put("windSpeedMs", it.toDouble()) }
                put("weatherCode", h.weatherCode)
                put("weatherLabel", h.weatherLabel)
            })
        }
    }

    private fun encodeDaily(list: List<WeatherDailyForecast>): JSONArray = JSONArray().apply {
        list.forEach { d ->
            put(JSONObject().apply {
                put("dateText", d.dateText)
                put("weatherLabel", d.weatherLabel)
                if (d.minTempC.isFinite()) put("minTempC", d.minTempC.toDouble())
                if (d.maxTempC.isFinite()) put("maxTempC", d.maxTempC.toDouble())
                put("precipitationMm", d.precipitationMm.toDouble())
                d.precipProbabilityPercent?.let { put("precipProbabilityPercent", it) }
                put("windSpeedMs", d.windSpeedMs.toDouble())
                d.windDirectionDegree?.let { put("windDirectionDegree", it) }
                put("windGustMs", d.windGustMs.toDouble())
                put("visibilityKm", d.visibilityKm.toDouble())
                d.uvIndexMax?.let { put("uvIndexMax", it.toDouble()) }
                put("sunriseTimeText", d.sunriseTimeText)
                put("sunsetTimeText", d.sunsetTimeText)
                d.apparentTempMaxC?.let { put("apparentTempMaxC", it.toDouble()) }
                d.apparentTempMinC?.let { put("apparentTempMinC", it.toDouble()) }
                d.daylightDurationSeconds?.let { put("daylightDurationSeconds", it.toDouble()) }
                d.sunshineDurationSeconds?.let { put("sunshineDurationSeconds", it.toDouble()) }
                d.precipitationHours?.let { put("precipitationHours", it.toDouble()) }
            })
        }
    }

    private fun decodeSnapshot(snapObj: JSONObject?): WeatherSnapshot {
        val o = snapObj ?: JSONObject()
        return WeatherSnapshot(
            source = o.optString("source", "离线缓存"),
            temperatureC = o.optFloatOrNull("temperatureC"),
            feelsLikeC = o.optFloatOrNull("feelsLikeC"),
            precipitationMm = o.optFloatOrNull("precipitationMm"),
            humidityPercent = o.optIntOrNull("humidityPercent"),
            pressureHpa = o.optFloatOrNull("pressureHpa"),
            seaLevelPressureHpa = o.optFloatOrNull("seaLevelPressureHpa"),
            windSpeedMs = o.optFloatOrNull("windSpeedMs"),
            windGustMs = o.optFloatOrNull("windGustMs"),
            windDirectionDegree = o.optIntOrNull("windDirectionDegree"),
            uvIndex = o.optFloatOrNull("uvIndex"),
            visibilityKm = o.optFloatOrNull("visibilityKm"),
            cloudCoverPercent = o.optIntOrNull("cloudCoverPercent"),
            dewPointC = o.optFloatOrNull("dewPointC"),
            sunriseTimeText = o.optString("sunriseTimeText", "--"),
            sunsetTimeText = o.optString("sunsetTimeText", "--"),
            updateTimeMillis = o.optLong("updateTimeMillis", 0L),
        )
    }

    private fun decodeHourly(hourlyArr: JSONArray?): List<WeatherHourlyPoint> {
        val arr = hourlyArr ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val h = arr.optJSONObject(i) ?: continue
                add(
                    WeatherHourlyPoint(
                        timeText = h.optString("timeText", ""),
                        temperatureC = h.optFloatOrNull("temperatureC"),
                        precipProbabilityPercent = h.optIntOrNull("precipProbabilityPercent"),
                        windSpeedMs = h.optFloatOrNull("windSpeedMs"),
                        weatherCode = h.optInt("weatherCode", -1),
                        weatherLabel = h.optString("weatherLabel", ""),
                    )
                )
            }
        }
    }

    private fun decodeDaily(dailyArr: JSONArray?): List<WeatherDailyForecast> {
        val arr = dailyArr ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val d = arr.optJSONObject(i) ?: continue
                add(
                    WeatherDailyForecast(
                        dateText = d.optString("dateText", ""),
                        weatherLabel = d.optString("weatherLabel", ""),
                        minTempC = d.optFloatOrNull("minTempC") ?: Float.NaN,
                        maxTempC = d.optFloatOrNull("maxTempC") ?: Float.NaN,
                        precipitationMm = d.optFloatOrNull("precipitationMm") ?: 0f,
                        precipProbabilityPercent = d.optIntOrNull("precipProbabilityPercent"),
                        windSpeedMs = d.optFloatOrNull("windSpeedMs") ?: 0f,
                        windDirectionDegree = d.optIntOrNull("windDirectionDegree"),
                        windGustMs = d.optFloatOrNull("windGustMs") ?: 0f,
                        visibilityKm = d.optFloatOrNull("visibilityKm") ?: 0f,
                        uvIndexMax = d.optFloatOrNull("uvIndexMax"),
                        sunriseTimeText = d.optString("sunriseTimeText", "--"),
                        sunsetTimeText = d.optString("sunsetTimeText", "--"),
                        apparentTempMaxC = d.optFloatOrNull("apparentTempMaxC"),
                        apparentTempMinC = d.optFloatOrNull("apparentTempMinC"),
                        daylightDurationSeconds = d.optFloatOrNull("daylightDurationSeconds"),
                        sunshineDurationSeconds = d.optFloatOrNull("sunshineDurationSeconds"),
                        precipitationHours = d.optFloatOrNull("precipitationHours"),
                    )
                )
            }
        }
    }

    companion object {
        private const val KEY_CURRENT = "current_location_weather_json"
        private const val KEY_REGIONS = "offline_region_weather_json"
        private const val KEY_FAVORITES = "favorite_weather_locations_json"
    }
}

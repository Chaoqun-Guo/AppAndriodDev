package com.gogogo.appgo.data

import androidx.core.content.edit
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs

enum class FavoritePlaceCategory(val glyph: String) {
    GENERAL("★"),
    HOME("⌂"),
    PEAK("▲"),
    WATER("≈"),
    CAMP("△"),
    PARKING("P"),
}

data class FavoritePlace(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val category: FavoritePlaceCategory = FavoritePlaceCategory.GENERAL,
)

/**
 * Local-only persistent store for frequently visited destinations (home, trailheads, camps, summits).
 * Supports instant one-tap loading as navigation destination or multi-stop route planner endpoint.
 */
object FavoritePlacesStore {
    private const val PREFS_NAME = "appgo_favorite_places"
    private const val KEY_LIST = "places_json"
    private const val MAX_ITEMS = 120
    private const val DEDUP_EPS_DEG = 0.00015 // ~15m

    private val _placesFlow = MutableStateFlow<List<FavoritePlace>>(emptyList())
    val placesFlow: StateFlow<List<FavoritePlace>> = _placesFlow.asStateFlow()

    @Volatile
    private var loaded = false

    fun load(context: Context): List<FavoritePlace> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LIST, null)
        val parsed = decodeJson(raw)
        _placesFlow.value = parsed
        loaded = true
        return parsed
    }

    fun getAll(context: Context): List<FavoritePlace> {
        if (!loaded) load(context)
        return _placesFlow.value
    }

    fun addOrUpdate(
        context: Context,
        name: String,
        latitude: Double,
        longitude: Double,
        category: FavoritePlaceCategory = FavoritePlaceCategory.GENERAL,
    ): FavoritePlace {
        val current = getAll(context).toMutableList()
        val cleanName = name.trim().ifBlank { "%.4f, %.4f".format(latitude, longitude) }.take(36)
        val existingIdx = current.indexOfFirst {
            abs(it.latitude - latitude) < DEDUP_EPS_DEG && abs(it.longitude - longitude) < DEDUP_EPS_DEG
        }
        val entry = FavoritePlace(
            id = if (existingIdx >= 0) current[existingIdx].id else UUID.randomUUID().toString(),
            name = cleanName,
            latitude = latitude,
            longitude = longitude,
            createdAtMillis = System.currentTimeMillis(),
            category = category,
        )
        if (existingIdx >= 0) {
            current.removeAt(existingIdx)
        }
        current.add(0, entry)
        val trimmed = current.take(MAX_ITEMS)
        persist(context, trimmed)
        return entry
    }

    fun updateMeta(context: Context, id: String, newName: String, newCategory: FavoritePlaceCategory) {
        val cleanName = newName.trim().take(36)
        if (cleanName.isEmpty()) return
        val updated = getAll(context).map { item ->
            if (item.id == id) item.copy(name = cleanName, category = newCategory) else item
        }
        persist(context, updated)
    }

    fun replaceAllFromJson(context: Context, rawJson: String) {
        val decoded = decodeJson(rawJson).take(MAX_ITEMS)
        persist(context, decoded)
    }

    fun remove(context: Context, id: String) {
        val updated = getAll(context).filterNot { it.id == id }
        persist(context, updated)
    }

    private fun persist(context: Context, items: List<FavoritePlace>) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit {
            putString(KEY_LIST, encodeJson(items))
        }
        _placesFlow.value = items
        loaded = true
    }

    fun encodeJson(items: List<FavoritePlace>): String {
        val arr = JSONArray()
        items.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("lat", p.latitude)
                    put("lon", p.longitude)
                    put("ts", p.createdAtMillis)
                    put("cat", p.category.name)
                }
            )
        }
        return arr.toString()
    }

    fun decodeJson(raw: String?): List<FavoritePlace> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = o.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val lat = o.optDouble("lat", Double.NaN)
                    val lon = o.optDouble("lon", Double.NaN)
                    if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) continue
                    val catName = o.optString("cat", "")
                    val cat = runCatching { FavoritePlaceCategory.valueOf(catName) }
                        .getOrDefault(FavoritePlaceCategory.GENERAL)
                    add(
                        FavoritePlace(
                            id = id,
                            name = name,
                            latitude = lat,
                            longitude = lon,
                            createdAtMillis = o.optLong("ts", 0L),
                            category = cat,
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}

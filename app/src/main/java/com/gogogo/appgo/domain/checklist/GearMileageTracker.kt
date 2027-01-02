package com.gogogo.appgo.domain.checklist

import com.gogogo.appgo.domain.stats.TrackActivityCategory
import com.gogogo.appgo.domain.stats.TrackActivityClassifier
import com.gogogo.appgo.model.GpsLogFileItem
import org.json.JSONArray
import org.json.JSONObject

data class GearMileageItem(
    val id: String,
    val name: String,
    val startEpochMillis: Long,
    val limitKm: Double,
    /** `"ALL"` or a [TrackActivityCategory.name]. */
    val categoryFilter: String = "ALL",
)

data class GearMileageProgress(
    val usedKm: Double,
    val limitKm: Double,
    val ratio: Float,
    val isOverLimit: Boolean,
    val isWarning: Boolean,
)

/**
 * Pure offline equipment mileage & wear tracker computed strictly from local GPX track logs.
 */
object GearMileageTracker {
    const val WARNING_RATIO = 0.85f

    fun computeProgress(
        item: GearMileageItem,
        tracks: List<GpsLogFileItem>,
    ): GearMileageProgress {
        val usedMeters = tracks.sumOf { track ->
            if (track.createdAtMillis < item.startEpochMillis) return@sumOf 0.0
            if (item.categoryFilter != "ALL") {
                val cat = TrackActivityClassifier.classify(
                    track.name,
                    track.totalDistanceMeters,
                    track.durationSeconds,
                )
                if (cat.name != item.categoryFilter) return@sumOf 0.0
            }
            track.totalDistanceMeters.coerceAtLeast(0.0)
        }
        val usedKm = usedMeters / 1000.0
        val safeLimit = item.limitKm.coerceAtLeast(1.0)
        val ratio = (usedKm / safeLimit).toFloat().coerceAtLeast(0f)
        return GearMileageProgress(
            usedKm = usedKm,
            limitKm = safeLimit,
            ratio = ratio,
            isOverLimit = ratio >= 1f,
            isWarning = ratio >= WARNING_RATIO && ratio < 1f,
        )
    }

    fun toJson(items: List<GearMileageItem>): String = JSONArray().apply {
        items.forEach { item ->
            put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("startMs", item.startEpochMillis)
                    put("limitKm", item.limitKm)
                    put("category", item.categoryFilter)
                },
            )
        }
    }.toString()

    fun fromJson(raw: String?): List<GearMileageItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = o.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val startMs = o.optLong("startMs", 0L).coerceAtLeast(0L)
                    val limitKm = o.optDouble("limitKm", 500.0).takeIf { it.isFinite() && it >= 1.0 } ?: 500.0
                    val cat = o.optString("category", "ALL").ifBlank { "ALL" }
                    add(GearMileageItem(id, name, startMs, limitKm, cat))
                }
            }
        }.getOrDefault(emptyList())
    }
}

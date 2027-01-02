package com.gogogo.appgo.domain.journal

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class TripJournalEntry(
    val id: String,
    val title: String,
    val dateLabel: String,
    val distanceKm: Double,
    val climbMeters: Int,
    val weatherNote: String,
    val campStatus: String,
    val waterSupply: String,
    val notes: String,
    val updatedAtMs: Long,
)

/**
 * Pure Kotlin storage & Markdown formatter for offline multi-day trip/camp journal entries.
 */
object TripJournalStore {

    fun toJson(entries: List<TripJournalEntry>): String = JSONArray().apply {
        entries.forEach { e ->
            put(
                JSONObject().apply {
                    put("id", e.id)
                    put("title", e.title)
                    put("date", e.dateLabel)
                    put("distKm", e.distanceKm)
                    put("climbM", e.climbMeters)
                    put("weather", e.weatherNote)
                    put("camp", e.campStatus)
                    put("water", e.waterSupply)
                    put("notes", e.notes)
                    put("ts", e.updatedAtMs)
                },
            )
        }
    }.toString()

    fun fromJson(raw: String?): List<TripJournalEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val title = o.optString("title").takeIf { it.isNotBlank() } ?: continue
                    add(
                        TripJournalEntry(
                            id = id,
                            title = title,
                            dateLabel = o.optString("date"),
                            distanceKm = o.optDouble("distKm", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                            climbMeters = o.optInt("climbM", 0).coerceAtLeast(0),
                            weatherNote = o.optString("weather"),
                            campStatus = o.optString("camp"),
                            waterSupply = o.optString("water"),
                            notes = o.optString("notes"),
                            updatedAtMs = o.optLong("ts", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun formatMarkdown(entries: List<TripJournalEntry>, isZh: Boolean): String {
        if (entries.isEmpty()) return ""
        val sb = StringBuilder()
        val totalDist = entries.sumOf { it.distanceKm }
        val totalClimb = entries.sumOf { it.climbMeters }
        if (isZh) {
            sb.appendLine("# AppGo 行程日志（共 ${entries.size} 段）")
            sb.appendLine("- 累计里程：${String.format(Locale.US, "%.2f", totalDist)} km · 累计爬升：+$totalClimb m")
        } else {
            sb.appendLine("# AppGo Trip Journal (${entries.size} entries)")
            sb.appendLine("- Total Distance: ${String.format(Locale.US, "%.2f", totalDist)} km · Total Climb: +$totalClimb m")
        }
        sb.appendLine()
        entries.forEachIndexed { idx, e ->
            sb.appendLine("## ${idx + 1}. ${e.title}${if (e.dateLabel.isNotBlank()) " (${e.dateLabel})" else ""}")
            val stats = String.format(Locale.US, "%.2f km · +%d m", e.distanceKm, e.climbMeters)
            sb.appendLine("- **$stats**")
            if (e.weatherNote.isNotBlank()) sb.appendLine("- ${if (isZh) "天气" else "Weather"}: ${e.weatherNote}")
            if (e.campStatus.isNotBlank()) sb.appendLine("- ${if (isZh) "营地" else "Camp"}: ${e.campStatus}")
            if (e.waterSupply.isNotBlank()) sb.appendLine("- ${if (isZh) "水源/补给" else "Water/Supply"}: ${e.waterSupply}")
            if (e.notes.isNotBlank()) sb.appendLine("  > ${e.notes}")
            sb.appendLine()
        }
        return sb.toString().trimEnd()
    }
}

package com.gogogo.appgo.model

enum class GpsLogMode(val label: String) {
    MANUAL("手动"),
    AUTO("自动"),
}

enum class GpsRecordStep {
    SELECT_MODE,
    MANUAL_RUNNING,
    AUTO_SETUP,
    AUTO_RUNNING,
}

enum class WaypointCategory(val label: String, val symbol: String, val colorHex: String) {
    WATER("水源", "Water Source", "#0288D1"),
    CAMP("营地", "Campground", "#2E7D32"),
    DANGER("危险", "Danger Area", "#C62828"),
    JUNCTION("岔路", "Crossing", "#EF6C00"),
    VIEW("观景", "Scenic Area", "#6A1B9A"),
    NOTE("备注", "Flag", "#455A64");

    companion object {
        fun fromSymbol(symbol: String?): WaypointCategory {
            if (symbol.isNullOrBlank()) return NOTE
            return entries.firstOrNull {
                it.symbol.equals(symbol.trim(), ignoreCase = true) ||
                    it.label == symbol.trim() ||
                    it.name.equals(symbol.trim(), ignoreCase = true)
            } ?: NOTE
        }
    }
}

data class GpsTrackPoint(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double?,
    val timestampMillis: Long,
    val speedMps: Double?,
    val pressureHpa: Float? = null,
    val heartRateBpm: Int? = null,
)

data class GpsWaypoint(
    val name: String,
    val category: WaypointCategory,
    val note: String,
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double?,
    val timestampMillis: Long,
    val photoFileName: String? = null,
)

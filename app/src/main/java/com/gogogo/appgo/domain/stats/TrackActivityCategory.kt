package com.gogogo.appgo.domain.stats

enum class TrackActivityCategory {
    HIKE,
    BIKE,
    RUN,
    DRIVE,
    OTHER,
}

/**
 * Pure offline classifier assigning an outdoor activity category to a GPX track
 * using filename/preset keywords first and average speed as fallback when unlabeled.
 */
object TrackActivityClassifier {
    fun classify(
        fileName: String,
        distanceMeters: Double,
        durationSeconds: Long,
    ): TrackActivityCategory {
        val lower = fileName.lowercase()
        when {
            lower.contains("徒步") || lower.contains("登山") || lower.contains("爬山") ||
                lower.contains("hike") || lower.contains("trek") || lower.contains("climb") -> return TrackActivityCategory.HIKE
            lower.contains("骑行") || lower.contains("单车") || lower.contains("山地车") ||
                lower.contains("bike") || lower.contains("cycle") || lower.contains("mtb") -> return TrackActivityCategory.BIKE
            lower.contains("跑步") || lower.contains("越野跑") || lower.contains("慢跑") ||
                lower.contains("run") || lower.contains("jog") -> return TrackActivityCategory.RUN
            lower.contains("驾车") || lower.contains("自驾") || lower.contains("开车") ||
                lower.contains("drive") || lower.contains("car") -> return TrackActivityCategory.DRIVE
        }
        if (distanceMeters > 50.0 && durationSeconds > 30L) {
            val kmh = (distanceMeters / durationSeconds.toDouble()) * 3.6
            return when {
                kmh >= 25.0 -> TrackActivityCategory.DRIVE
                kmh >= 12.0 -> TrackActivityCategory.BIKE
                kmh >= 7.0 -> TrackActivityCategory.RUN
                kmh >= 0.5 -> TrackActivityCategory.HIKE
                else -> TrackActivityCategory.OTHER
            }
        }
        return TrackActivityCategory.OTHER
    }
}

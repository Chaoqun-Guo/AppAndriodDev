package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.model.GpsTrackPoint
import kotlin.math.abs

enum class GradeBand { FLAT, MODERATE, STEEP, EXTREME }

data class GradeBandBucket(
    val band: GradeBand,
    val distanceMeters: Double,
    val fraction: Float,
)

data class TrackGradeReport(
    val hasAltitudeData: Boolean,
    val totalAnalyzedMeters: Double,
    val uphillMeters: Double,
    val downhillMeters: Double,
    val avgClimbGradePercent: Float,
    val maxUphillGradePercent: Float,
    val maxDownhillGradePercent: Float,
    val buckets: List<GradeBandBucket>,
)

/**
 * Pure offline slope/grade profile analyzer for recorded GPX tracks.
 * Groups consecutive points until horizontal distance >= [MIN_SEGMENT_METERS] to suppress
 * barometric/GPS elevation noise, and clamps unrealistic spikes to ±[MAX_ABS_GRADE_PERCENT].
 */
object TrackGradeAnalyzer {
    const val MIN_SEGMENT_METERS = 15.0
    const val MAX_ABS_GRADE_PERCENT = 60.0

    fun analyze(points: List<GpsTrackPoint>): TrackGradeReport {
        val withAlt = points.filter { it.altitudeMeters != null && it.altitudeMeters.isFinite() }
        if (withAlt.size < 2) {
            return TrackGradeReport(
                hasAltitudeData = false,
                totalAnalyzedMeters = 0.0,
                uphillMeters = 0.0,
                downhillMeters = 0.0,
                avgClimbGradePercent = 0f,
                maxUphillGradePercent = 0f,
                maxDownhillGradePercent = 0f,
                buckets = emptyList(),
            )
        }

        val bandDist = mutableMapOf(
            GradeBand.FLAT to 0.0,
            GradeBand.MODERATE to 0.0,
            GradeBand.STEEP to 0.0,
            GradeBand.EXTREME to 0.0,
        )
        var totalMeters = 0.0
        var uphillMeters = 0.0
        var downhillMeters = 0.0
        var uphillGain = 0.0
        var maxUp = 0.0
        var maxDown = 0.0

        var anchor = withAlt.first()
        var accHoriz = 0.0
        for (i in 1 until withAlt.size) {
            val prev = withAlt[i - 1]
            val cur = withAlt[i]
            val step = ReplayDomain.haversineMeters(
                prev.latitude, prev.longitude,
                cur.latitude, cur.longitude,
            )
            accHoriz += step
            if (accHoriz < MIN_SEGMENT_METERS && i != withAlt.lastIndex) continue
            if (accHoriz < 1.0) continue

            val dAlt = (cur.altitudeMeters ?: 0.0) - (anchor.altitudeMeters ?: 0.0)
            val rawGrade = (dAlt / accHoriz) * 100.0
            val grade = rawGrade.coerceIn(-MAX_ABS_GRADE_PERCENT, MAX_ABS_GRADE_PERCENT)
            val absGrade = abs(grade)

            val band = when {
                absGrade < 5.0 -> GradeBand.FLAT
                absGrade < 12.0 -> GradeBand.MODERATE
                absGrade < 20.0 -> GradeBand.STEEP
                else -> GradeBand.EXTREME
            }
            bandDist[band] = (bandDist[band] ?: 0.0) + accHoriz
            totalMeters += accHoriz

            if (grade >= 1.5) {
                uphillMeters += accHoriz
                uphillGain += (grade / 100.0) * accHoriz
                if (grade > maxUp) maxUp = grade
            } else if (grade <= -1.5) {
                downhillMeters += accHoriz
                if (-grade > maxDown) maxDown = -grade
            }

            anchor = cur
            accHoriz = 0.0
        }

        if (totalMeters <= 0.0) {
            return TrackGradeReport(
                hasAltitudeData = false,
                totalAnalyzedMeters = 0.0,
                uphillMeters = 0.0,
                downhillMeters = 0.0,
                avgClimbGradePercent = 0f,
                maxUphillGradePercent = 0f,
                maxDownhillGradePercent = 0f,
                buckets = emptyList(),
            )
        }

        val avgClimb = if (uphillMeters > 0.0) ((uphillGain / uphillMeters) * 100.0).toFloat() else 0f
        val buckets = GradeBand.entries.map { b ->
            val d = bandDist[b] ?: 0.0
            GradeBandBucket(
                band = b,
                distanceMeters = d,
                fraction = (d / totalMeters).toFloat().coerceIn(0f, 1f),
            )
        }

        return TrackGradeReport(
            hasAltitudeData = true,
            totalAnalyzedMeters = totalMeters,
            uphillMeters = uphillMeters,
            downhillMeters = downhillMeters,
            avgClimbGradePercent = avgClimb,
            maxUphillGradePercent = maxUp.toFloat(),
            maxDownhillGradePercent = maxDown.toFloat(),
            buckets = buckets,
        )
    }
}

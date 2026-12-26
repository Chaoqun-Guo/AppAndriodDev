package com.gogogo.appgo.domain.stats

import com.gogogo.appgo.model.GpsLogFileItem

enum class MilestoneId {
    FIRST_TRACK,
    TEN_KM,
    FIFTY_KM,
    CLIMBER_1K,
    SUMMIT_5K,
    TRACKS_10,
}

data class MilestoneBadge(
    val id: MilestoneId,
    val unlocked: Boolean,
    val progressFraction: Float,
    val currentValue: Double,
    val targetValue: Double,
)

data class PersonalBests(
    val longestDistanceFile: GpsLogFileItem?,
    val biggestClimbFile: GpsLogFileItem?,
    val longestDurationFile: GpsLogFileItem?,
)

data class OutdoorMilestoneReport(
    val totalTracks: Int,
    val totalDistanceMeters: Double,
    val totalElevationGainMeters: Double,
    val totalDurationSeconds: Long,
    val unlockedCount: Int,
    val badges: List<MilestoneBadge>,
    val personalBests: PersonalBests,
)

/**
 * Pure Kotlin lifetime outdoor achievement & personal-best calculator.
 * Computed 100% locally from saved GPX summaries with zero cloud dependency.
 */
object OutdoorMilestones {

    fun compute(files: List<GpsLogFileItem>): OutdoorMilestoneReport {
        val totalTracks = files.size
        val totalDist = files.sumOf { it.totalDistanceMeters.coerceAtLeast(0.0) }
        val totalGain = files.sumOf { it.totalElevationGainMeters.coerceAtLeast(0.0) }
        val totalDur = files.sumOf { it.durationSeconds.coerceAtLeast(0L) }

        fun badge(id: MilestoneId, current: Double, target: Double): MilestoneBadge {
            val safe = current.coerceAtLeast(0.0)
            return MilestoneBadge(
                id = id,
                unlocked = safe >= target,
                progressFraction = (safe / target).toFloat().coerceIn(0f, 1f),
                currentValue = safe,
                targetValue = target,
            )
        }

        val badges = listOf(
            badge(MilestoneId.FIRST_TRACK, totalTracks.toDouble(), 1.0),
            badge(MilestoneId.TEN_KM, totalDist, 10_000.0),
            badge(MilestoneId.FIFTY_KM, totalDist, 50_000.0),
            badge(MilestoneId.CLIMBER_1K, totalGain, 1_000.0),
            badge(MilestoneId.SUMMIT_5K, totalGain, 5_000.0),
            badge(MilestoneId.TRACKS_10, totalTracks.toDouble(), 10.0),
        )

        val pbs = PersonalBests(
            longestDistanceFile = files.filter { it.totalDistanceMeters > 0.0 }.maxByOrNull { it.totalDistanceMeters },
            biggestClimbFile = files.filter { it.totalElevationGainMeters > 0.0 }.maxByOrNull { it.totalElevationGainMeters },
            longestDurationFile = files.filter { it.durationSeconds > 0L }.maxByOrNull { it.durationSeconds },
        )

        return OutdoorMilestoneReport(
            totalTracks = totalTracks,
            totalDistanceMeters = totalDist,
            totalElevationGainMeters = totalGain,
            totalDurationSeconds = totalDur,
            unlockedCount = badges.count { it.unlocked },
            badges = badges,
            personalBests = pbs,
        )
    }
}

package com.gogogo.appgo.domain.stats

import com.gogogo.appgo.model.GpsLogFileItem
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class SummaryPeriod {
    MONTH,
    QUARTER,
    YEAR,
    ALL,
}

data class PeriodSummary(
    val period: SummaryPeriod,
    val titleLabel: String,
    val trackCount: Int,
    val totalDistanceMeters: Double,
    val totalElevationGainMeters: Double,
    val totalDurationSeconds: Long,
    val longestTrackName: String?,
    val longestTrackMeters: Double,
    val highestClimbName: String?,
    val highestClimbMeters: Double,
    val categoryCounts: Map<TrackActivityCategory, Int>,
    /** Ordered `(label, distanceMeters)` buckets for the poster's distance trend chart. */
    val trendBuckets: List<Pair<String, Double>> = emptyList(),
)

/**
 * Pure Kotlin summary aggregator for monthly, quarterly, yearly, and all-time outdoor posters.
 */
object PeriodSummaryCalculator {
    fun summarize(
        tracks: List<GpsLogFileItem>,
        period: SummaryPeriod,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        isZh: Boolean = true,
    ): PeriodSummary {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val (startDate, title) = when (period) {
            SummaryPeriod.MONTH -> today.withDayOfMonth(1) to (
                if (isZh) "${today.year}年${today.monthValue}月 总结" else "${today.year}-${"%02d".format(today.monthValue)} Summary"
                )
            SummaryPeriod.QUARTER -> {
                val q = ((today.monthValue - 1) / 3) + 1
                val firstMonth = (q - 1) * 3 + 1
                LocalDate.of(today.year, firstMonth, 1) to (
                    if (isZh) "${today.year}年 Q$q 户外总结" else "${today.year} Q$q Summary"
                    )
            }
            SummaryPeriod.YEAR -> LocalDate.of(today.year, 1, 1) to (
                if (isZh) "${today.year} 年度户外总结" else "${today.year} Year in Review"
                )
            SummaryPeriod.ALL -> LocalDate.of(1970, 1, 1) to (
                if (isZh) "历史全部户外总结" else "All-Time Summary"
                )
        }
        val startMs = startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMs = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val nonEmpty = tracks.filter { it.totalDistanceMeters > 1.0 || it.durationSeconds > 0L }
        val filtered = if (period == SummaryPeriod.ALL) {
            nonEmpty
        } else {
            nonEmpty.filter { it.createdAtMillis in startMs until endMs }
        }
        val longest = filtered.maxByOrNull { it.totalDistanceMeters }
        val highest = filtered.maxByOrNull { it.totalElevationGainMeters }
        val catCounts = filtered.groupingBy {
            TrackActivityClassifier.classify(it.name, it.totalDistanceMeters, it.durationSeconds)
        }.eachCount()
        val trendBuckets = buildTrendBuckets(filtered, period, today, zoneId, isZh)

        return PeriodSummary(
            period = period,
            titleLabel = title,
            trackCount = filtered.size,
            totalDistanceMeters = filtered.sumOf { it.totalDistanceMeters.coerceAtLeast(0.0) },
            totalElevationGainMeters = filtered.sumOf { it.totalElevationGainMeters.coerceAtLeast(0.0) },
            totalDurationSeconds = filtered.sumOf { it.durationSeconds.coerceAtLeast(0L) },
            longestTrackName = longest?.name?.removeSuffix(".gpx"),
            longestTrackMeters = longest?.totalDistanceMeters ?: 0.0,
            highestClimbName = highest?.name?.removeSuffix(".gpx"),
            highestClimbMeters = highest?.totalElevationGainMeters ?: 0.0,
            categoryCounts = catCounts,
            trendBuckets = trendBuckets,
        )
    }

    private fun buildTrendBuckets(
        tracks: List<GpsLogFileItem>,
        period: SummaryPeriod,
        today: LocalDate,
        zoneId: ZoneId,
        isZh: Boolean,
    ): List<Pair<String, Double>> {
        if (tracks.isEmpty()) return emptyList()
        val dated = tracks.map {
            val d = Instant.ofEpochMilli(it.createdAtMillis).atZone(zoneId).toLocalDate()
            d to it.totalDistanceMeters.coerceAtLeast(0.0)
        }
        return when (period) {
            SummaryPeriod.MONTH -> {
                val buckets = DoubleArray(4)
                dated.forEach { (d, dist) ->
                    val weekIdx = ((d.dayOfMonth - 1) / 7).coerceIn(0, 3)
                    buckets[weekIdx] += dist
                }
                (0 until 4).map { idx ->
                    val lbl = if (isZh) "第${idx + 1}周" else "W${idx + 1}"
                    lbl to buckets[idx]
                }
            }
            SummaryPeriod.QUARTER -> {
                val q = ((today.monthValue - 1) / 3) + 1
                val firstMonth = (q - 1) * 3 + 1
                val months = (firstMonth until firstMonth + 3).toList()
                val byMonth = dated.groupBy { it.first.monthValue }
                months.map { m ->
                    val lbl = if (isZh) "${m}月" else "M$m"
                    lbl to (byMonth[m]?.sumOf { it.second } ?: 0.0)
                }
            }
            SummaryPeriod.YEAR -> {
                val byMonth = dated.groupBy { it.first.monthValue }
                (1..12).map { m ->
                    val lbl = if (isZh) "${m}" else "$m"
                    lbl to (byMonth[m]?.sumOf { it.second } ?: 0.0)
                }
            }
            SummaryPeriod.ALL -> {
                val byYearMonth = dated
                    .groupBy { it.first.year to it.first.monthValue }
                    .toSortedMap(compareBy<Pair<Int, Int>> { it.first }.thenBy { it.second })
                byYearMonth.entries.toList().takeLast(6).map { (ym, list) ->
                    val lbl = "${ym.first % 100}/${"%02d".format(ym.second)}"
                    lbl to list.sumOf { it.second }
                }
            }
        }
    }
}

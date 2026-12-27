package com.gogogo.appgo.ui.screens.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.GpxAnalytics
import com.gogogo.appgo.data.GpxTrackDetail
import com.gogogo.appgo.domain.navigation.HikeDifficulty
import com.gogogo.appgo.domain.navigation.HikePlanner
import com.gogogo.appgo.domain.sensor.HeartRateZones
import com.gogogo.appgo.domain.sensor.HrZoneId
import com.gogogo.appgo.ui.common.CollapsibleSectionCard
import com.gogogo.appgo.ui.common.formatDuration
import com.gogogo.appgo.ui.theme.appSemanticColors
import java.time.LocalTime
import kotlin.math.roundToInt

/**
 * Modular insight cards for GPX track detail view:
 * - [HikePlannerCard]: Naismith/Tobler ETA, difficulty index, calories, hydration & sunset margin.
 * - [HeartRateZonesCard]: Z1–Z5 heart-rate zone distribution based on Tanaka max HR.
 */
@Composable
fun HikePlannerCard(
    detail: GpxTrackDetail,
    userWeightKg: Int,
    ambientTempC: Float?,
    sunsetTimeText: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val hikePlan = remember(detail, userWeightKg, ambientTempC, sunsetTimeText) {
        HikePlanner.evaluate(
            distanceMeters = detail.totalDistanceMeters,
            elevationGainMeters = detail.elevationGainMeters,
            elevationLossMeters = detail.elevationLossMeters,
            points = detail.points,
            userWeightKg = userWeightKg,
            ambientTempC = ambientTempC,
            sunsetTimeText = sunsetTimeText,
            nowLocalTime = LocalTime.now(),
        )
    }
    val diffLabel = stringResource(
        when (hikePlan.difficulty) {
            HikeDifficulty.EASY -> R.string.hike_plan_diff_easy
            HikeDifficulty.MODERATE -> R.string.hike_plan_diff_mod
            HikeDifficulty.HARD -> R.string.hike_plan_diff_hard
            HikeDifficulty.EXPERT -> R.string.hike_plan_diff_expert
        },
    )
    val sem = appSemanticColors()
    val diffColor = when (hikePlan.difficulty) {
        HikeDifficulty.EASY -> sem.safe
        HikeDifficulty.MODERATE -> sem.cool
        HikeDifficulty.HARD -> sem.warn
        HikeDifficulty.EXPERT -> sem.danger
    }
    CollapsibleSectionCard(
        title = stringResource(R.string.hike_plan_title),
        subtitle = stringResource(
            R.string.hike_plan_subtitle,
            diffLabel,
            hikePlan.difficultyScore,
            GpxAnalytics.formatCompactDuration(hikePlan.toblerSeconds),
            "%.1f".format(hikePlan.recommendedWaterLiters),
        ),
        expanded = expanded,
        onToggle = onToggle,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InsightStatCell(Modifier.weight(1f), stringResource(R.string.hike_plan_diff), "$diffLabel · ${hikePlan.difficultyScore}")
            InsightStatCell(Modifier.weight(1f), stringResource(R.string.hike_plan_naismith), GpxAnalytics.formatCompactDuration(hikePlan.naismithSeconds))
            InsightStatCell(Modifier.weight(1f), stringResource(R.string.hike_plan_tobler), GpxAnalytics.formatCompactDuration(hikePlan.toblerSeconds))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InsightStatCell(Modifier.weight(1f), stringResource(R.string.hike_plan_max_slope), "${"%.1f".format(hikePlan.maxSlopePercent)}%")
            InsightStatCell(Modifier.weight(1f), stringResource(R.string.hike_plan_calories), "${hikePlan.estimatedCaloriesKcal} kcal")
            InsightStatCell(Modifier.weight(1f), stringResource(R.string.hike_plan_water), "${"%.1f".format(hikePlan.recommendedWaterLiters)} L")
        }
        val margin = hikePlan.sunsetMarginMinutes
        val eta = hikePlan.etaLocalTimeText
        if (margin != null && eta != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = if (margin >= 0) sem.safeBg else sem.warnBg,
            ) {
                Text(
                    text = if (margin >= 0) {
                        stringResource(R.string.hike_plan_sunset_ok, eta, margin)
                    } else {
                        stringResource(R.string.hike_plan_sunset_late, eta, -margin)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (margin >= 0) sem.safe else diffColor,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@Composable
fun HeartRateZonesCard(
    detail: GpxTrackDetail,
    userAge: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val report = remember(detail.points, userAge) {
        HeartRateZones.analyze(detail.points, age = userAge)
    } ?: return
    val sem = appSemanticColors()

    CollapsibleSectionCard(
        title = stringResource(R.string.hr_zones_title),
        subtitle = stringResource(R.string.hr_zones_subtitle, report.avgBpm, report.maxBpm, report.estimatedMaxHr),
        expanded = expanded,
        onToggle = onToggle,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InsightStatCell(Modifier.weight(1f), stringResource(R.string.hr_stat_avg), "${report.avgBpm} bpm")
            InsightStatCell(Modifier.weight(1f), stringResource(R.string.hr_stat_max), "${report.maxBpm} bpm")
            InsightStatCell(Modifier.weight(1f), stringResource(R.string.hr_stat_min), "${report.minBpm} bpm")
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            report.zones.forEach { bucket ->
                val (labelRes, barColor) = when (bucket.id) {
                    HrZoneId.Z1_RECOVERY -> R.string.hr_zone_z1 to sem.neutral
                    HrZoneId.Z2_AEROBIC -> R.string.hr_zone_z2 to sem.safe
                    HrZoneId.Z3_TEMPO -> R.string.hr_zone_z3 to sem.cool
                    HrZoneId.Z4_THRESHOLD -> R.string.hr_zone_z4 to sem.warn
                    HrZoneId.Z5_MAX -> R.string.hr_zone_z5 to sem.danger
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${stringResource(labelRes)} (${bucket.minBpm}~${bucket.maxBpm})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            "${formatDuration(bucket.durationSeconds)} · ${bucket.percentage.roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        val frac = (bucket.percentage / 100f).coerceIn(0f, 1f)
                        if (frac > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac.coerceAtLeast(0.03f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(barColor),
                            )
                        }
                    }
                }
            }
        }
        Text(
            text = stringResource(R.string.hr_zones_tanaka_note, userAge, report.estimatedMaxHr),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Offline slope/grade steepness breakdown card for GPX track detail view.
 */
@Composable
fun TrackGradeCard(
    detail: GpxTrackDetail,
    unitSystem: com.gogogo.appgo.model.UnitSystem,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val report = remember(detail.points) {
        com.gogogo.appgo.domain.navigation.TrackGradeAnalyzer.analyze(detail.points)
    }
    if (!report.hasAltitudeData) return
    val sem = appSemanticColors()
    CollapsibleSectionCard(
        title = stringResource(R.string.grade_title),
        subtitle = stringResource(
            R.string.grade_subtitle,
            "%.1f".format(report.maxUphillGradePercent),
            com.gogogo.appgo.ui.common.formatDistance(report.uphillMeters, unitSystem),
        ),
        expanded = expanded,
        onToggle = onToggle,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InsightStatCell(Modifier.weight(1f), stringResource(R.string.grade_avg_climb), "${"%.1f".format(report.avgClimbGradePercent)}%")
            InsightStatCell(Modifier.weight(1f), stringResource(R.string.grade_max_up), "+${"%.1f".format(report.maxUphillGradePercent)}%")
            InsightStatCell(Modifier.weight(1f), stringResource(R.string.grade_max_down), "-${"%.1f".format(report.maxDownhillGradePercent)}%")
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InsightStatCell(Modifier.weight(1f), stringResource(R.string.grade_up_dist), com.gogogo.appgo.ui.common.formatDistance(report.uphillMeters, unitSystem))
            InsightStatCell(Modifier.weight(1f), stringResource(R.string.grade_down_dist), com.gogogo.appgo.ui.common.formatDistance(report.downhillMeters, unitSystem))
        }
        // Stacked steepness distribution bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            report.buckets.filter { it.fraction > 0f }.forEach { b ->
                val color = when (b.band) {
                    com.gogogo.appgo.domain.navigation.GradeBand.FLAT -> sem.safe
                    com.gogogo.appgo.domain.navigation.GradeBand.MODERATE -> sem.cool
                    com.gogogo.appgo.domain.navigation.GradeBand.STEEP -> sem.warn
                    com.gogogo.appgo.domain.navigation.GradeBand.EXTREME -> sem.danger
                }
                Box(
                    modifier = Modifier
                        .weight(b.fraction.coerceAtLeast(0.02f))
                        .fillMaxHeight()
                        .background(color),
                )
            }
        }
        // Per-band breakdown rows
        report.buckets.forEach { b ->
            val (labelRes, color) = when (b.band) {
                com.gogogo.appgo.domain.navigation.GradeBand.FLAT -> R.string.grade_band_flat to sem.safe
                com.gogogo.appgo.domain.navigation.GradeBand.MODERATE -> R.string.grade_band_mod to sem.cool
                com.gogogo.appgo.domain.navigation.GradeBand.STEEP -> R.string.grade_band_steep to sem.warn
                com.gogogo.appgo.domain.navigation.GradeBand.EXTREME -> R.string.grade_band_extreme to sem.danger
            }
            val pct = (b.fraction * 100f).roundToInt()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(8.dp)
                            .height(8.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(color),
                    )
                    Text(stringResource(labelRes), style = MaterialTheme.typography.labelSmall)
                }
                Text(
                    "${com.gogogo.appgo.ui.common.formatDistance(b.distanceMeters, unitSystem)} · $pct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = stringResource(R.string.grade_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun InsightStatCell(
    modifier: Modifier,
    label: String,
    value: String,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

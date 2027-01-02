package com.gogogo.appgo.ui.screens.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.GpxTrackDetail
import com.gogogo.appgo.domain.navigation.CheckpointKind
import com.gogogo.appgo.domain.navigation.RouteCheckpointPlanner
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.common.CollapsibleSectionCard
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.theme.appSemanticColors
import java.time.LocalTime

private val START_PRESETS = listOf(-1, 6, 7, 8, 9) // -1 = Now

/**
 * Collapsible offline route checkpoint / split planner card inside History track detail.
 * Tapping any checkpoint jumps the map highlight marker directly to that track index.
 */
@Composable
internal fun RouteCheckpointCard(
    detail: GpxTrackDetail,
    unitSystem: UnitSystem,
    ambientTempC: Float?,
    sunsetTimeText: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    onJumpToPointIndex: (Int) -> Unit,
) {
    if (detail.points.size < 2) return
    val sem = appSemanticColors()
    var startHourPreset by rememberSaveable(detail.fileName) { mutableIntStateOf(-1) }
    val startLabel = stringResource(R.string.ckpt_start)
    val peakLabel = stringResource(R.string.ckpt_peak)
    val endLabel = stringResource(R.string.ckpt_end)

    val startTime = remember(startHourPreset) {
        if (startHourPreset < 0) LocalTime.now() else LocalTime.of(startHourPreset, 0)
    }
    val effectiveSunset = remember(sunsetTimeText, detail.points) {
        val clean = sunsetTimeText?.trim().orEmpty()
        if (clean.contains(":") && !clean.contains("--")) clean
        else {
            val first = detail.points.first()
            val win = com.gogogo.appgo.domain.weather.DaylightWindowCalculator.compute(first.latitude, first.longitude)
            win.sunsetMillis?.let { win.formatClock(it) }
        }
    }
    val checkpoints = remember(detail.points, detail.waypoints, startHourPreset, effectiveSunset, ambientTempC) {
        RouteCheckpointPlanner.buildCheckpoints(
            points = detail.points,
            waypoints = detail.waypoints,
            startLabel = startLabel,
            peakLabel = peakLabel,
            endLabel = endLabel,
            startTime = startTime,
            sunsetTimeText = effectiveSunset,
            ambientTempC = ambientTempC,
        )
    }
    if (checkpoints.size < 2) return
    val lateCount = checkpoints.count { it.isAfterSunset }

    CollapsibleSectionCard(
        title = stringResource(R.string.ckpt_card_title),
        subtitle = if (lateCount > 0) {
            stringResource(R.string.ckpt_card_sub_late, checkpoints.size, lateCount)
        } else {
            stringResource(R.string.ckpt_card_sub, checkpoints.size, checkpoints.last().etaClockHHmm ?: "--")
        },
        expanded = expanded,
        onToggle = onToggle,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.ckpt_depart_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            START_PRESETS.forEach { preset ->
                val selected = preset == startHourPreset
                val label = if (preset < 0) stringResource(R.string.ckpt_depart_now) else "%02d:00".format(preset)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        if (selected) 1.dp else 0.5.dp,
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { startHourPreset = preset },
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            checkpoints.forEach { ckpt ->
                val dotColor = when (ckpt.kind) {
                    CheckpointKind.START -> sem.safe
                    CheckpointKind.HIGHEST_POINT -> sem.warn
                    CheckpointKind.END -> sem.danger
                    CheckpointKind.WAYPOINT -> MaterialTheme.colorScheme.primary
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (ckpt.isAfterSunset) sem.warnBg else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onJumpToPointIndex(ckpt.pointIndex) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    ckpt.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (ckpt.isAfterSunset) {
                                    Text(
                                        stringResource(R.string.ckpt_after_sunset),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = sem.warn,
                                    )
                                }
                            }
                            val detailLine = buildList {
                                add(formatDistance(ckpt.cumulativeDistanceMeters, unitSystem))
                                ckpt.elevationMeters?.let { add(formatAltitude(it, unitSystem)) }
                                if (ckpt.segmentGainMeters >= 5.0) add("↑${formatAltitude(ckpt.segmentGainMeters, unitSystem)}")
                                if (ckpt.segmentLossMeters >= 5.0) add("↓${formatAltitude(ckpt.segmentLossMeters, unitSystem)}")
                                if (ckpt.segmentWaterLiters >= 0.1) add("${ckpt.segmentWaterLiters} L")
                            }.joinToString(" · ")
                            Text(
                                detailLine,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            ckpt.etaClockHHmm ?: "--",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = if (ckpt.isAfterSunset) sem.warn else MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
        Text(
            stringResource(R.string.ckpt_tap_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

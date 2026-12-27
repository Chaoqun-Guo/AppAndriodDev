package com.gogogo.appgo.ui.screens.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.stats.MilestoneId
import com.gogogo.appgo.domain.stats.OutdoorMilestones
import com.gogogo.appgo.model.GpsLogFileItem
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.common.CollapsibleSectionCard
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.common.formatDuration
import com.gogogo.appgo.ui.theme.appSemanticColors

/**
 * Collapsible lifetime outdoor achievements & personal bests card for History tab.
 */
@Composable
fun HistoryMilestonesCard(
    files: List<GpsLogFileItem>,
    unitSystem: UnitSystem,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val report = remember(files) { OutdoorMilestones.compute(files) }
    val sem = appSemanticColors()

    CollapsibleSectionCard(
        title = stringResource(R.string.ms_title),
        subtitle = stringResource(R.string.ms_subtitle, report.unlockedCount, report.badges.size),
        expanded = expanded,
        onToggle = onToggle,
    ) {
        HistoryMilestonesContent(files = files, unitSystem = unitSystem)
    }
}

/**
 * Reusable inner content for personal bests and milestone badge progress grid.
 */
@Composable
fun HistoryMilestonesContent(
    files: List<GpsLogFileItem>,
    unitSystem: UnitSystem,
) {
    val report = remember(files) { OutdoorMilestones.compute(files) }
    val sem = appSemanticColors()
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Personal Bests row
        val pbs = report.personalBests
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PbCell(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.ms_pb_dist),
                value = pbs.longestDistanceFile?.let { formatDistance(it.totalDistanceMeters, unitSystem) } ?: "--",
                trackName = pbs.longestDistanceFile?.name?.removeSuffix(".gpx").orEmpty(),
            )
            PbCell(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.ms_pb_climb),
                value = pbs.biggestClimbFile?.let { formatAltitude(it.totalElevationGainMeters, unitSystem) } ?: "--",
                trackName = pbs.biggestClimbFile?.name?.removeSuffix(".gpx").orEmpty(),
            )
            PbCell(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.ms_pb_time),
                value = pbs.longestDurationFile?.let { formatDuration(it.durationSeconds) } ?: "--",
                trackName = pbs.longestDurationFile?.name?.removeSuffix(".gpx").orEmpty(),
            )
        }

        // Milestone badge grid (2 columns x 3 rows)
        report.badges.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pair.forEach { badge ->
                    val (emoji, titleRes, targetHint) = when (badge.id) {
                        MilestoneId.FIRST_TRACK -> Triple("🥾", R.string.ms_first_track, "${badge.currentValue.toInt()}/1")
                        MilestoneId.TEN_KM -> Triple("🧭", R.string.ms_10km, "${formatDistance(badge.currentValue, unitSystem)} / ${formatDistance(badge.targetValue, unitSystem)}")
                        MilestoneId.FIFTY_KM -> Triple("🏔️", R.string.ms_50km, "${formatDistance(badge.currentValue, unitSystem)} / ${formatDistance(badge.targetValue, unitSystem)}")
                        MilestoneId.CLIMBER_1K -> Triple("⛰️", R.string.ms_climb_1k, "${formatAltitude(badge.currentValue, unitSystem)} / ${formatAltitude(badge.targetValue, unitSystem)}")
                        MilestoneId.SUMMIT_5K -> Triple("🚩", R.string.ms_climb_5k, "${formatAltitude(badge.currentValue, unitSystem)} / ${formatAltitude(badge.targetValue, unitSystem)}")
                        MilestoneId.TRACKS_10 -> Triple("📖", R.string.ms_tracks_10, "${badge.currentValue.toInt()}/10")
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = if (badge.unlocked) sem.safeBg else MaterialTheme.colorScheme.surfaceContainer,
                        border = if (badge.unlocked) BorderStroke(1.dp, sem.safe.copy(alpha = 0.45f)) else null,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "$emoji ${stringResource(titleRes)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (badge.unlocked) sem.safe else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (badge.unlocked) {
                                    Text("✓", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = sem.safe)
                                }
                            }
                            LinearProgressIndicator(
                                progress = { badge.progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = if (badge.unlocked) sem.safe else MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                gapSize = 0.dp,
                                drawStopIndicator = {},
                            )
                            Text(
                                targetHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PbCell(
    modifier: Modifier,
    label: String,
    value: String,
    trackName: String,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
            if (trackName.isNotBlank()) {
                Text(
                    trackName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

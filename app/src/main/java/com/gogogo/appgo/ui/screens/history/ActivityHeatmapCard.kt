package com.gogogo.appgo.ui.screens.history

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.stats.ActivityHeatmap
import com.gogogo.appgo.domain.stats.HeatmapDay
import com.gogogo.appgo.model.GpsLogFileItem
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.common.formatDistance
import java.time.format.DateTimeFormatter

/**
 * Compact 12-week GitHub-style hiking activity heatmap calendar using Material theme tokens.
 */
@Composable
fun ActivityHeatmapContent(
    files: List<GpsLogFileItem>,
    unitSystem: UnitSystem,
    modifier: Modifier = Modifier,
) {
    val report = remember(files) { ActivityHeatmap.build(files, weeksCount = 12) }
    val cs = MaterialTheme.colorScheme
    var selectedDay by remember(files) { mutableStateOf<HeatmapDay?>(null) }
    val monthFmt = remember { DateTimeFormatter.ofPattern("MM/dd") }

    fun cellColor(level: Int, isFuture: Boolean) = when {
        isFuture -> cs.surfaceContainerLow.copy(alpha = 0.45f)
        level <= 0 -> cs.surfaceContainerHigh
        level == 1 -> cs.primary.copy(alpha = 0.25f)
        level == 2 -> cs.primary.copy(alpha = 0.48f)
        level == 3 -> cs.primary.copy(alpha = 0.72f)
        else -> cs.primary
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HeatmapStatPill(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.heatmap_active_days),
                value = "${report.activeDays}",
            )
            HeatmapStatPill(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.heatmap_current_streak),
                value = "${report.currentStreakDays}d",
            )
            HeatmapStatPill(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.heatmap_longest_streak),
                value = "${report.longestStreakDays}d",
            )
        }

        // Scrollable 12-week × 7-day heatmap matrix
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = cs.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    report.weeks.forEach { week ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            week.forEach { day ->
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(cellColor(day.level, day.isFuture))
                                        .clickable(enabled = !day.isFuture) {
                                            selectedDay = day
                                        },
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = selectedDay?.let { d ->
                            if (d.tripCount > 0) {
                                stringResource(
                                    R.string.heatmap_day_detail,
                                    d.date.format(monthFmt),
                                    d.tripCount,
                                    formatDistance(d.distanceMeters, unitSystem),
                                )
                            } else {
                                stringResource(R.string.heatmap_day_empty, d.date.format(monthFmt))
                            }
                        } ?: stringResource(R.string.heatmap_hint),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = cs.onSurfaceVariant,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.heatmap_less), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        (0..4).forEach { lvl ->
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(cellColor(lvl, false)),
                            )
                        }
                        Text(stringResource(R.string.heatmap_more), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeatmapStatPill(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

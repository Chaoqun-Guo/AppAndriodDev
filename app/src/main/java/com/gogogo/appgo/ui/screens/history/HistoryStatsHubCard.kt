package com.gogogo.appgo.ui.screens.history

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.ActivityStatsAggregator
import com.gogogo.appgo.data.PeriodPosterRenderer
import com.gogogo.appgo.domain.stats.OutdoorMilestones
import com.gogogo.appgo.domain.stats.PeriodSummaryCalculator
import com.gogogo.appgo.domain.stats.SummaryPeriod
import com.gogogo.appgo.model.GpsLogFileItem
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.common.CollapsibleSectionCard
import com.gogogo.appgo.ui.theme.AppLanguageHelper
import java.util.Locale

/**
 * Unified collapsible History Stats & Achievements Hub (Trend Chart + Period Poster Share,
 * Activity Heatmap Calendar, and Milestones / Personal Bests).
 */
@Composable
internal fun HistoryStatsHubCard(
    visibleFiles: List<GpsLogFileItem>,
    unitSystem: UnitSystem,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var statsHubTab by rememberSaveable { mutableStateOf("TREND") }
    var statsPeriodMode by rememberSaveable { mutableStateOf("WEEK") }
    var statsMetricMode by rememberSaveable { mutableStateOf("DIST") }
    var posterPeriod by rememberSaveable { mutableStateOf("YEAR") }

    val trendBuckets = remember(visibleFiles, statsPeriodMode) {
        if (statsPeriodMode == "MONTH") {
            ActivityStatsAggregator.aggregateMonthly(visibleFiles)
        } else {
            ActivityStatsAggregator.aggregateWeekly(visibleFiles)
        }
    }
    val milestoneReport = remember(visibleFiles) { OutdoorMilestones.compute(visibleFiles) }
    val periodSubtitle = stringResource(
        if (statsPeriodMode == "MONTH") R.string.history_trend_6m_chip else R.string.history_trend_6w_chip,
    )

    CollapsibleSectionCard(
        title = stringResource(R.string.history_stats_hub_title),
        subtitle = stringResource(
            R.string.history_stats_hub_subtitle,
            periodSubtitle,
            milestoneReport.unlockedCount,
            milestoneReport.badges.size,
        ),
        expanded = expanded,
        onToggle = onToggleExpanded,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                "TREND" to stringResource(R.string.history_stats_tab_trend),
                "CALENDAR" to stringResource(R.string.history_stats_tab_calendar),
                "MILESTONES" to stringResource(R.string.history_stats_tab_milestones),
            ).forEach { (tabKey, tabLabel) ->
                val selected = statsHubTab == tabKey
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { statsHubTab = tabKey },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tabLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        when (statsHubTab) {
            "TREND" -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "WEEK" to stringResource(R.string.history_trend_6w_chip),
                            "MONTH" to stringResource(R.string.history_trend_6m_chip),
                        ).forEach { (k, label) ->
                            AssistChip(
                                onClick = { statsPeriodMode = k },
                                label = { Text(label) },
                                border = if (statsPeriodMode == k) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                else AssistChipDefaults.assistChipBorder(enabled = true),
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "DIST" to stringResource(R.string.history_metric_dist),
                            "GAIN" to stringResource(R.string.history_metric_gain),
                        ).forEach { (k, label) ->
                            AssistChip(
                                onClick = { statsMetricMode = k },
                                label = { Text(label) },
                                border = if (statsMetricMode == k) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                else AssistChipDefaults.assistChipBorder(enabled = true),
                            )
                        }
                    }
                }
                ActivityTrendBarChart(
                    buckets = trendBuckets,
                    showDistance = statsMetricMode == "DIST",
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(
                        "MONTH" to R.string.poster_period_month,
                        "QUARTER" to R.string.poster_period_quarter,
                        "YEAR" to R.string.poster_period_year,
                        "ALL" to R.string.poster_period_all,
                    ).forEach { (key, resId) ->
                        val active = posterPeriod == key
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { posterPeriod = key },
                        ) {
                            Text(
                                text = stringResource(resId),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    OutlinedButton(
                        onClick = {
                            val period = SummaryPeriod.valueOf(posterPeriod)
                            val langTag = AppLanguageHelper.currentLanguageTag(context)
                            val isZh = if (langTag.isNotBlank()) langTag.startsWith("zh", true)
                            else Locale.getDefault().language.equals("zh", true)
                            val summary = PeriodSummaryCalculator.summarize(
                                tracks = visibleFiles,
                                period = period,
                                isZh = isZh,
                            )
                            runCatching {
                                val png = PeriodPosterRenderer.renderPosterPng(
                                    context = context,
                                    summary = summary,
                                    unitSystem = unitSystem,
                                    isZh = isZh,
                                )
                                PeriodPosterRenderer.sharePoster(context, png, summary.titleLabel)
                            }.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    err.message ?: resources.getString(R.string.hist_err_unknown),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(stringResource(R.string.poster_share_summary_btn), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
            "CALENDAR" -> ActivityHeatmapContent(files = visibleFiles, unitSystem = unitSystem)
            else -> HistoryMilestonesContent(files = visibleFiles, unitSystem = unitSystem)
        }
    }
}

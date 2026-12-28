package com.gogogo.appgo.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import java.io.File
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.ui.common.ChartCornerShape
import com.gogogo.appgo.ui.common.chartFrameBorder
import com.gogogo.appgo.ui.common.drawChartAnnotationBadge
import com.gogogo.appgo.ui.common.drawChartGrid
import com.gogogo.appgo.ui.common.rememberAppChartColors
import com.gogogo.appgo.R
import com.gogogo.appgo.data.ActivityPeriodBucket
import com.gogogo.appgo.data.ActivityStatsAggregator
import com.gogogo.appgo.data.GpxAnalytics
import com.gogogo.appgo.data.GpxTrackDetail
import com.gogogo.appgo.data.KmlExporter
import com.gogogo.appgo.data.OfflineBasemapOption
import com.gogogo.appgo.data.OfflineDownloadRequest
import com.gogogo.appgo.data.OfflineMapEstimator
import com.gogogo.appgo.domain.navigation.TrackCleaner
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.AppEmptyState
import com.gogogo.appgo.ui.common.CollapsibleSectionCard
import com.gogogo.appgo.ui.screens.history.ActivityTrendBarChart
import com.gogogo.appgo.ui.screens.history.GpxElevationChart
import com.gogogo.appgo.ui.screens.history.GpxTrackCanvas
import com.gogogo.appgo.ui.screens.history.MetricItem
import com.gogogo.appgo.ui.theme.AppRadii
import com.gogogo.appgo.ui.common.MapLibreTrackView
import com.gogogo.appgo.ui.common.OfflineMapPickerDialog
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlinx.coroutines.launch
import com.gogogo.appgo.ui.common.TrackMapBasemap
import com.gogogo.appgo.ui.common.localizedLabel
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.common.formatDateTime
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.common.formatDuration
import com.gogogo.appgo.ui.common.formatPace
import kotlin.math.cos
import kotlin.math.roundToInt


@Composable
internal fun GpxTrackDetailView(
    modifier: Modifier = Modifier,
    detail: GpxTrackDetail,
    offlineMapStatus: String,
    onBack: () -> Unit,
    onResume: () -> Unit,
    onUseAsReference: () -> Unit,
    onDownloadOfflineMap: (OfflineDownloadRequest) -> Unit,
    onShare: () -> Unit,
    onCleanTrack: () -> Unit,
    onTrimTrack: (Float, Float) -> Unit,
    onSharePoster: () -> Unit,
    onExport: () -> Unit,
    onExportKml: () -> Unit,
    unitSystem: com.gogogo.appgo.model.UnitSystem = com.gogogo.appgo.model.UnitSystem.METRIC,
    userWeightKg: Int = 68,
    userAge: Int = 28,
    ambientTempC: Float? = null,
    sunsetTimeText: String? = null,
    onUpdateWaypoint: (Int, String, com.gogogo.appgo.model.WaypointCategory, String) -> Unit = { _, _, _, _ -> },
    onDeleteWaypoint: (Int) -> Unit = {},
    onDemCalibrated: () -> Unit = {},
) {
    val cleanPreview = remember(detail.points) { TrackCleaner.clean(detail.points) }
    var confirmCleanVisible by remember { mutableStateOf(false) }
    var demDialogVisible by remember { mutableStateOf(false) }
    var trimDialogVisible by remember { mutableStateOf(false) }
    var reportDialogVisible by remember { mutableStateOf(false) }
    val reverseScope = androidx.compose.runtime.rememberCoroutineScope()
    val reverseCtx = LocalContext.current
    var trimRange by remember(detail.fileName) { mutableStateOf(0f..1f) }
    var selectedBasemap by rememberSaveable { mutableStateOf(TrackMapBasemap.OPENTOPO_HIKING) }
    var moreStatsExpanded by rememberSaveable { mutableStateOf(false) }
    var hikePlanExpanded by rememberSaveable { mutableStateOf(false) }
    var hrZonesExpanded by rememberSaveable { mutableStateOf(false) }
    var gradeExpanded by rememberSaveable { mutableStateOf(false) }
    var elevationExpanded by rememberSaveable { mutableStateOf(false) }
    var splitsExpanded by rememberSaveable { mutableStateOf(false) }
    var waypointsExpanded by rememberSaveable { mutableStateOf(false) }
    var corridorPickerVisible by remember { mutableStateOf(false) }
    var cursorProgress by remember { mutableFloatStateOf(0f) }
    var cursorActive by remember { mutableStateOf(false) }
    var isReplaying by remember { mutableStateOf(false) }
    var replaySpeed by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(2) }

    androidx.compose.runtime.LaunchedEffect(isReplaying, replaySpeed, detail.fileName) {
        if (!isReplaying || detail.points.size < 2) return@LaunchedEffect
        cursorActive = true
        while (isReplaying) {
            kotlinx.coroutines.delay(60L)
            val (next, done) = com.gogogo.appgo.domain.replay.TrackReplayController.advanceFraction(
                currentFraction = cursorProgress,
                deltaMillis = 60L,
                speedMultiplier = replaySpeed,
            )
            cursorProgress = next
            if (done) {
                isReplaying = false
            }
        }
    }

    val cumulativeSeries = remember(detail.points) { GpxAnalytics.buildCumulativeSeries(detail.points) }
    val kmSplits = remember(detail.points) { GpxAnalytics.computeKmSplits(detail.points) }
    val highlightIdx = if (cursorActive && detail.points.isNotEmpty()) {
        (cursorProgress.coerceIn(0f, 1f) * detail.points.lastIndex).roundToInt().coerceIn(0, detail.points.lastIndex)
    } else -1
    val highlightEntry = cumulativeSeries.getOrNull(highlightIdx)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(detail.trackName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(detail.fileName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = onBack) { Text(stringResource(R.string.rec_btn_back)) }
        }

        // Core Hero Metrics
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.LG),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = com.gogogo.appgo.ui.theme.AppDimensions.TonalCard),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetricItem(Modifier.weight(1f), stringResource(R.string.det_stat_dist), formatDistance(detail.totalDistanceMeters, unitSystem))
                MetricItem(Modifier.weight(1f), stringResource(R.string.det_stat_dur), if (detail.durationSeconds > 0) formatDuration(detail.durationSeconds) else "--")
                MetricItem(Modifier.weight(1f), stringResource(R.string.det_stat_climb), formatAltitude(detail.elevationGainMeters, unitSystem))
                MetricItem(Modifier.weight(1f), stringResource(R.string.det_stat_pts), "${detail.points.size}")
            }
        }

        // Track Map Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.LG),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = com.gogogo.appgo.ui.theme.AppDimensions.TonalCard),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TrackMapBasemap.entries.forEach { basemap ->
                        AssistChip(
                            onClick = { selectedBasemap = basemap },
                            label = { Text(basemap.localizedLabel()) },
                            border = if (selectedBasemap == basemap) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else AssistChipDefaults.assistChipBorder(enabled = true),
                        )
                    }
                }
                if (selectedBasemap == TrackMapBasemap.OFFLINE_CANVAS) {
                    GpxTrackCanvas(
                        points = detail.points,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                } else {
                    MapLibreTrackView(
                        points = detail.points,
                        basemap = selectedBasemap,
                        waypoints = detail.waypoints,
                        highlightPoint = highlightEntry?.point,
                        showControls = true,
                        segmentBreakIndices = detail.segmentBreakIndices,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }
                Text(
                    stringResource(R.string.det_map_legend, selectedBasemap.attribution),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Interactive Track Replay Bar synced with Map highlight marker & Elevation curve
                if (detail.points.size >= 2) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (cursorActive && highlightEntry != null) {
                        val elapsedSec = detail.startTimeMillis?.let { start ->
                            ((highlightEntry.point.timestampMillis - start) / 1000L).coerceAtLeast(0L)
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                buildString {
                                    append(formatDistance(highlightEntry.cumulativeDistanceMeters, unitSystem))
                                    elapsedSec?.takeIf { it > 0L }?.let {
                                        append(" · ")
                                        append(formatDuration(it))
                                    }
                                    highlightEntry.point.altitudeMeters?.let {
                                        append(" · ")
                                        append(formatAltitude(it, unitSystem))
                                    }
                                    highlightEntry.point.speedMps?.let {
                                        append(" · ")
                                        append(com.gogogo.appgo.ui.common.formatMps(it, unitSystem))
                                    }
                                    highlightEntry.point.heartRateBpm?.takeIf { it in 20..260 }?.let {
                                        append(" · ♥ ${it}bpm")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                maxLines = 1,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val btnHeight = com.gogogo.appgo.ui.theme.AppDimensions.CompactButtonHeight
                        Button(
                            onClick = {
                                if (!isReplaying && cursorProgress >= 0.999f) {
                                    cursorProgress = 0f
                                }
                                cursorActive = true
                                isReplaying = !isReplaying
                            },
                            modifier = Modifier.height(btnHeight),
                            shape = RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.Control),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val iconColor = MaterialTheme.colorScheme.onPrimary
                                Canvas(modifier = Modifier.width(10.dp).height(11.dp)) {
                                    if (isReplaying) {
                                        val barW = size.width * 0.30f
                                        drawRect(color = iconColor, size = size.copy(width = barW))
                                        drawRect(
                                            color = iconColor,
                                            topLeft = androidx.compose.ui.geometry.Offset(size.width - barW, 0f),
                                            size = size.copy(width = barW),
                                        )
                                    } else {
                                        val path = androidx.compose.ui.graphics.Path().apply {
                                            moveTo(0f, 0f)
                                            lineTo(size.width, size.height / 2f)
                                            lineTo(0f, size.height)
                                            close()
                                        }
                                        drawPath(path = path, color = iconColor)
                                    }
                                }
                                Text(
                                    text = stringResource(if (isReplaying) R.string.replay_pause else R.string.replay_play),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                )
                            }
                        }
                        Slider(
                            value = cursorProgress,
                            onValueChange = {
                                isReplaying = false
                                cursorProgress = it
                                cursorActive = true
                            },
                            valueRange = 0f..1f,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = {
                                replaySpeed = com.gogogo.appgo.domain.replay.TrackReplayController.nextSpeed(replaySpeed)
                            },
                            modifier = Modifier.height(btnHeight),
                            shape = RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.Control),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        ) {
                            Text("${replaySpeed}×", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                        if (cursorActive || cursorProgress > 0f) {
                            OutlinedButton(
                                onClick = {
                                    isReplaying = false
                                    cursorProgress = 0f
                                    cursorActive = false
                                },
                                modifier = Modifier.height(btnHeight),
                                shape = RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.Control),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            ) {
                                Text("↺", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // DRAWER: 更多统计数据
        CollapsibleSectionCard(
            title = stringResource(R.string.det_more_stats_title),
            subtitle = stringResource(
                R.string.det_more_stats_sub,
                detail.averagePaceSecondsPerKm?.let { formatPace(it, unitSystem) } ?: "--",
                formatAltitude(detail.elevationLossMeters, unitSystem),
            ),
            expanded = moreStatsExpanded,
            onToggle = { moreStatsExpanded = !moreStatsExpanded },
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricItem(Modifier.weight(1f), stringResource(R.string.det_avg_speed), detail.averageSpeedMps?.let { com.gogogo.appgo.ui.common.formatMps(it, unitSystem) } ?: "--")
                MetricItem(Modifier.weight(1f), stringResource(R.string.det_max_speed), detail.maxSpeedMps?.let { com.gogogo.appgo.ui.common.formatMps(it, unitSystem) } ?: "--")
                MetricItem(Modifier.weight(1f), stringResource(R.string.det_elev_loss), formatAltitude(detail.elevationLossMeters, unitSystem))
            }
            val naismithText = GpxAnalytics.estimateNaismithSeconds(
                detail.totalDistanceMeters,
                detail.elevationGainMeters,
            )?.let { GpxAnalytics.formatCompactDuration(it) } ?: "--"
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricItem(
                    Modifier.weight(1f),
                    stringResource(R.string.det_elev_range),
                    if (detail.minElevationMeters != null && detail.maxElevationMeters != null) {
                        "${formatAltitude(detail.minElevationMeters, unitSystem)} ~ ${formatAltitude(detail.maxElevationMeters, unitSystem)}"
                    } else "--",
                )
                MetricItem(Modifier.weight(1f), stringResource(R.string.det_eta_hike), naismithText)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricItem(
                    Modifier.weight(1f),
                    stringResource(R.string.det_start_time),
                    detail.startTimeMillis?.let { formatDateTime(it) } ?: "--",
                )
            }
        }

        // DRAWER: 行程难度与补给规划 & 心率训练区间（已模块化抽离至 history/HistoryInsightsCards.kt）
        com.gogogo.appgo.ui.screens.history.HikePlannerCard(
            detail = detail,
            userWeightKg = userWeightKg,
            ambientTempC = ambientTempC,
            sunsetTimeText = sunsetTimeText,
            expanded = hikePlanExpanded,
            onToggle = { hikePlanExpanded = !hikePlanExpanded },
        )

        com.gogogo.appgo.ui.screens.history.HeartRateZonesCard(
            detail = detail,
            userAge = userAge,
            expanded = hrZonesExpanded,
            onToggle = { hrZonesExpanded = !hrZonesExpanded },
        )

        com.gogogo.appgo.ui.screens.history.TrackGradeCard(
            detail = detail,
            unitSystem = unitSystem,
            expanded = gradeExpanded,
            onToggle = { gradeExpanded = !gradeExpanded },
        )

        // DRAWER: 分公里配速表
        if (kmSplits.isNotEmpty()) {
            CollapsibleSectionCard(
                title = stringResource(R.string.det_splits_title),
                subtitle = stringResource(R.string.det_splits_sub, kmSplits.size),
                expanded = splitsExpanded,
                onToggle = { splitsExpanded = !splitsExpanded },
            ) {
                val slowestPace = kmSplits.mapNotNull { it.paceSecondsPerKm }.maxOrNull()?.coerceAtLeast(1) ?: 1
                kmSplits.forEach { split ->
                    val ratio = ((split.paceSecondsPerKm ?: 0).toFloat() / slowestPace.toFloat()).coerceIn(0.15f, 1f)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    stringResource(
                                        R.string.det_split_label,
                                        split.splitIndex,
                                        formatDistance(split.distanceMeters, unitSystem),
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "${split.paceSecondsPerKm?.let { formatPace(it, unitSystem) } ?: "--"} · ↑${formatAltitude(split.elevationGainMeters, unitSystem)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            val barBg = MaterialTheme.colorScheme.primaryContainer
                            val barFg = MaterialTheme.colorScheme.primary
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                            ) {
                                drawRect(color = barBg, size = size)
                                drawRect(
                                    color = barFg,
                                    size = size.copy(width = size.width * ratio),
                                )
                            }
                        }
                    }
                }
            }
        }

        // DRAWER: 海拔与心率曲线（带地图联动游标）
        val hrValues = remember(detail.points) {
            detail.points.mapNotNull { it.heartRateBpm?.takeIf { bpm -> bpm in 20..260 } }
        }
        val hasHrOverlay = hrValues.size >= 2
        CollapsibleSectionCard(
            title = stringResource(
                if (hasHrOverlay) R.string.history_elevation_hr_title else R.string.history_elevation_only_title
            ),
            subtitle = buildString {
                if (detail.minElevationMeters != null && detail.maxElevationMeters != null) {
                    append("${formatAltitude(detail.minElevationMeters, unitSystem)} ~ ${formatAltitude(detail.maxElevationMeters, unitSystem)}")
                } else {
                    append(stringResource(R.string.det_no_elev))
                }
                if (hasHrOverlay) {
                    append(stringResource(R.string.det_hr_summary, hrValues.average().roundToInt(), hrValues.max()))
                }
            },
            expanded = elevationExpanded,
            onToggle = { elevationExpanded = !elevationExpanded },
        ) {
            if (highlightEntry != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        stringResource(R.string.det_cursor_dist, formatDistance(highlightEntry.cumulativeDistanceMeters, unitSystem)) +
                            (highlightEntry.point.altitudeMeters?.let { stringResource(R.string.det_cursor_elev, formatAltitude(it, unitSystem)) } ?: "") +
                            (highlightEntry.point.heartRateBpm?.let { " · ♥ ${it}bpm" } ?: "") +
                            (highlightEntry.point.speedMps?.let { " · ${com.gogogo.appgo.ui.common.formatMps(it, unitSystem)}" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            GpxElevationChart(
                points = detail.points,
                cursorFraction = if (cursorActive) cursorProgress else null,
                chartHeight = 148.dp,
                modifier = Modifier.fillMaxWidth(),
            )
            if (detail.points.size >= 2) {
                Slider(
                    value = cursorProgress,
                    onValueChange = {
                        cursorProgress = it
                        cursorActive = true
                    },
                    valueRange = 0f..1f,
                )
                Text(
                    stringResource(R.string.history_chart_slider_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val hrZones = remember(detail.points) { GpxAnalytics.computeHrZones(detail.points) }
            if (hrZones.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    stringResource(R.string.det_hr_zones_title),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    hrZones.forEach { bucket ->
                        val pct = (bucket.ratio * 100f).roundToInt()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                bucket.label,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1.25f),
                            )
                            val scrimColor = appSemanticColors().overlayScrim
                            Canvas(
                                modifier = Modifier
                                    .weight(1.6f)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(3.5.dp)),
                            ) {
                                drawRect(color = scrimColor, size = size)
                                if (bucket.ratio > 0f) {
                                    drawRect(
                                        color = Color(bucket.colorHex),
                                        size = size.copy(width = size.width * bucket.ratio),
                                    )
                                }
                            }
                            Text(
                                "$pct%",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(bucket.colorHex),
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        // DRAWER: 航点清单（<wpt>）
        if (detail.waypoints.isNotEmpty()) {
            val context = LocalContext.current
            var previewPhotoFile by remember { mutableStateOf<Pair<String, File>?>(null) }
            var editingWptIndex by remember { mutableStateOf<Int?>(null) }
            var editWptName by remember { mutableStateOf("") }
            var editWptNote by remember { mutableStateOf("") }
            var editWptCategory by remember { mutableStateOf(com.gogogo.appgo.model.WaypointCategory.CAMP) }
            var deletingWptIndex by remember { mutableStateOf<Int?>(null) }
            CollapsibleSectionCard(
                title = stringResource(R.string.det_wpt_title),
                subtitle = stringResource(R.string.det_wpt_sub, detail.waypoints.size),
                expanded = waypointsExpanded,
                onToggle = { waypointsExpanded = !waypointsExpanded },
            ) {
                detail.waypoints.forEachIndexed { idx, wpt ->
                    val photoFile = wpt.photoFileName?.let { name ->
                        val f = File(File(context.filesDir, "waypoint_photos"), File(name).name)
                        if (f.exists() && f.isFile) f else null
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${wpt.category.label} · ${wpt.name}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                wpt.altitudeMeters?.let {
                                    Text(formatAltitude(it, unitSystem), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            if (wpt.note.isNotBlank()) {
                                Text(wpt.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${"%.5f".format(wpt.latitude)}, ${"%.5f".format(wpt.longitude)}" +
                                        if (wpt.timestampMillis > 0L) " · ${formatDateTime(wpt.timestampMillis)}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                            ) {
                                if (photoFile != null) {
                                    OutlinedButton(
                                        onClick = { previewPhotoFile = wpt.name to photoFile },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Text(stringResource(R.string.det_wpt_view_photo), style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        editingWptIndex = idx
                                        editWptName = wpt.name
                                        editWptNote = wpt.note
                                        editWptCategory = wpt.category
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(stringResource(R.string.wpt_edit), style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = { deletingWptIndex = idx },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        stringResource(R.string.wpt_delete),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            editingWptIndex?.let { idx ->
                AlertDialog(
                    onDismissRequest = { editingWptIndex = null },
                    title = { Text(stringResource(R.string.wpt_edit_title)) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = editWptName,
                                onValueChange = { editWptName = it },
                                label = { Text(stringResource(R.string.wpt_name_label)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                com.gogogo.appgo.model.WaypointCategory.entries.forEach { cat ->
                                    AssistChip(
                                        onClick = { editWptCategory = cat },
                                        label = { Text(cat.label) },
                                        border = if (editWptCategory == cat) {
                                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                        } else AssistChipDefaults.assistChipBorder(enabled = true),
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = editWptNote,
                                onValueChange = { editWptNote = it },
                                label = { Text(stringResource(R.string.wpt_note_label)) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                onUpdateWaypoint(idx, editWptName, editWptCategory, editWptNote)
                                editingWptIndex = null
                            },
                        ) { Text(stringResource(R.string.action_save)) }
                    },
                    dismissButton = {
                        OutlinedButton(onClick = { editingWptIndex = null }) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    },
                )
            }
            deletingWptIndex?.let { idx ->
                val targetName = detail.waypoints.getOrNull(idx)?.name ?: ""
                AlertDialog(
                    onDismissRequest = { deletingWptIndex = null },
                    title = { Text(stringResource(R.string.wpt_delete_title)) },
                    text = { Text(stringResource(R.string.wpt_delete_body, targetName)) },
                    confirmButton = {
                        Button(
                            onClick = {
                                onDeleteWaypoint(idx)
                                deletingWptIndex = null
                            },
                        ) { Text(stringResource(R.string.wpt_delete)) }
                    },
                    dismissButton = {
                        OutlinedButton(onClick = { deletingWptIndex = null }) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    },
                )
            }
            previewPhotoFile?.let { (title, file) ->
                val bmp = remember(file.absolutePath) {
                    runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                }
                Dialog(onDismissRequest = { previewPhotoFile = null }) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(stringResource(R.string.det_wpt_photo_title, title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = title,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(340.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                )
                            } else {
                                Text(stringResource(R.string.det_wpt_photo_err), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                            OutlinedButton(onClick = { previewPhotoFile = null }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.det_close))
                            }
                        }
                    }
                }
            }
        }

        // One-tap trail corridor offline map download & Track Spike Cleaner
        if (detail.points.isNotEmpty()) {
            OutlinedButton(
                onClick = { corridorPickerVisible = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.history_corridor_offline_btn))
            }
            if (cleanPreview.hasActionableFixes) {
                OutlinedButton(
                    onClick = { confirmCleanVisible = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        stringResource(
                            R.string.det_clean_banner_v2,
                            cleanPreview.removedSpikes,
                            cleanPreview.removedDuplicates,
                            cleanPreview.repairedAltitudeSpikes,
                        ),
                        color = appSemanticColors().warn,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            OutlinedButton(
                onClick = { demDialogVisible = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.dem_cal_open_btn), style = MaterialTheme.typography.labelMedium)
            }
            if (offlineMapStatus.isNotBlank()) {
                Text(
                    offlineMapStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        // Clean 1 primary + 4 compact secondary action layout (no cramped wrapping!)
        Button(
            onClick = onUseAsReference,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.MD),
        ) {
            Text(stringResource(R.string.history_set_nav_ref), fontWeight = FontWeight.Bold)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val compact = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
            OutlinedButton(onClick = onResume, modifier = Modifier.weight(1f), contentPadding = compact) {
                Text(stringResource(R.string.action_resume), maxLines = 1)
            }
            OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f), contentPadding = compact) {
                Text(stringResource(R.string.action_share), maxLines = 1)
            }
            OutlinedButton(onClick = onExport, modifier = Modifier.weight(1f), contentPadding = compact) {
                Text("GPX", maxLines = 1)
            }
            OutlinedButton(onClick = onExportKml, modifier = Modifier.weight(1f), contentPadding = compact) {
                Text("KML", maxLines = 1)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val compact = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
            OutlinedButton(
                onClick = {
                    trimRange = 0f..1f
                    trimDialogVisible = true
                },
                enabled = detail.points.size >= 4,
                modifier = Modifier.weight(1f),
                contentPadding = compact,
            ) {
                Text(stringResource(R.string.history_trim_btn), maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    reverseScope.launch {
                        val base = detail.fileName.removeSuffix(".gpx")
                        val outName = "${base}_${reverseCtx.getString(R.string.det_reverse_suffix)}"
                        val res = com.gogogo.appgo.data.GpsLogRepositoryProvider.get(reverseCtx)
                            .saveTrackAsNewFile(
                                desiredName = outName,
                                trackName = "${detail.trackName.ifBlank { base }} (${reverseCtx.getString(R.string.det_reverse_suffix)})",
                                points = detail.points.reversed(),
                                waypoints = detail.waypoints.reversed(),
                            )
                        res.onSuccess { saved ->
                            android.widget.Toast.makeText(
                                reverseCtx,
                                reverseCtx.getString(R.string.det_reverse_saved, saved),
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                            onDemCalibrated()
                        }.onFailure { err ->
                            android.widget.Toast.makeText(
                                reverseCtx,
                                err.message ?: "Reverse failed",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
                enabled = detail.points.size >= 2,
                modifier = Modifier.weight(1f),
                contentPadding = compact,
            ) {
                Text(stringResource(R.string.det_reverse_btn), maxLines = 1)
            }
            OutlinedButton(
                onClick = onSharePoster,
                enabled = detail.points.size >= 2,
                modifier = Modifier.weight(1f),
                contentPadding = compact,
            ) {
                Text(stringResource(R.string.history_poster_btn), maxLines = 1)
            }
            OutlinedButton(
                onClick = { reportDialogVisible = true },
                enabled = detail.points.isNotEmpty(),
                modifier = Modifier.weight(1f),
                contentPadding = compact,
            ) {
                Text(stringResource(R.string.report_open_btn), maxLines = 1)
            }
        }
    }

    if (trimDialogVisible) {
        val startIdx = (trimRange.start * detail.points.lastIndex).toInt().coerceIn(0, detail.points.lastIndex)
        val endIdx = (trimRange.endInclusive * detail.points.lastIndex).toInt().coerceIn(startIdx + 1, detail.points.lastIndex)
        val keptCount = (endIdx - startIdx + 1).coerceAtLeast(2)
        AlertDialog(
            onDismissRequest = { trimDialogVisible = false },
            title = { Text(stringResource(R.string.det_trim_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(
                            R.string.det_trim_range,
                            (trimRange.start * 100).roundToInt(),
                            (trimRange.endInclusive * 100).roundToInt(),
                            keptCount,
                            detail.points.size,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    RangeSlider(
                        value = trimRange,
                        onValueChange = { next ->
                            if (next.endInclusive - next.start >= 0.05f) {
                                trimRange = next
                            }
                        },
                        valueRange = 0f..1f,
                    )
                    Text(
                        stringResource(R.string.det_trim_note, detail.fileName.removeSuffix(".gpx")),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    trimDialogVisible = false
                    onTrimTrack(trimRange.start, trimRange.endInclusive)
                }) { Text(stringResource(R.string.det_trim_save)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { trimDialogVisible = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (confirmCleanVisible) {
        val beforeAlts = detail.points.mapNotNull { it.altitudeMeters?.takeIf(Double::isFinite) }
        val afterAlts = cleanPreview.cleanedPoints.mapNotNull { it.altitudeMeters?.takeIf(Double::isFinite) }
        AlertDialog(
            onDismissRequest = { confirmCleanVisible = false },
            title = { Text(stringResource(R.string.det_clean_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(
                            R.string.det_clean_body_v2,
                            cleanPreview.removedSpikes,
                            cleanPreview.removedDuplicates,
                            cleanPreview.repairedAltitudeSpikes,
                            cleanPreview.cleanedPoints.size,
                        ),
                    )
                    if (cleanPreview.repairedAltitudeSpikes > 0 && beforeAlts.isNotEmpty() && afterAlts.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = appSemanticColors().safeBg,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.det_clean_alt_preview,
                                    formatAltitude(beforeAlts.min(), unitSystem),
                                    formatAltitude(beforeAlts.max(), unitSystem),
                                    formatAltitude(afterAlts.min(), unitSystem),
                                    formatAltitude(afterAlts.max(), unitSystem),
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = appSemanticColors().safe,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    confirmCleanVisible = false
                    onCleanTrack()
                }) { Text(stringResource(R.string.det_clean_confirm)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { confirmCleanVisible = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (demDialogVisible) {
        com.gogogo.appgo.ui.screens.history.DemAltitudeDialog(
            detail = detail,
            unitSystem = unitSystem,
            onApplied = onDemCalibrated,
            onDismiss = { demDialogVisible = false },
        )
    }

    if (reportDialogVisible) {
        val ctx = LocalContext.current
        val isZh = remember(ctx) {
            val cfg = ctx.resources.configuration
            val locale = if (cfg.locales.isEmpty) java.util.Locale.getDefault() else cfg.locales[0]
            locale.language.startsWith("zh")
        }
        val reportText = remember(detail, unitSystem, isZh) {
            com.gogogo.appgo.domain.share.TrackReportFormatter.format(
                detail = detail,
                unitSystem = unitSystem,
                isZh = isZh,
            )
        }
        var copied by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { reportDialogVisible = false },
            title = { Text(stringResource(R.string.report_dialog_title)) },
            text = {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                ) {
                    Text(
                        text = reportText,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT, reportText)
                        }
                        runCatching {
                            ctx.startActivity(
                                android.content.Intent.createChooser(sendIntent, ctx.getString(R.string.report_share_chooser))
                            )
                        }
                    },
                ) { Text(stringResource(R.string.action_share)) }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("AppGo Trip Report", reportText))
                            copied = true
                        },
                    ) { Text(stringResource(if (copied) R.string.report_copied else R.string.report_copy_btn)) }
                    OutlinedButton(onClick = { reportDialogVisible = false }) {
                        Text(stringResource(R.string.det_close))
                    }
                }
            },
        )
    }

    if (corridorPickerVisible) {
        val corridor = OfflineMapEstimator.boundsForTrack(detail.points, paddingKm = 2.0)
        if (corridor != null) {
            OfflineMapPickerDialog(
                initialCenterLat = corridor.centerLat,
                initialCenterLon = corridor.centerLon,
                initialRadiusKm = corridor.approxRadiusKm(),
                initialBounds = corridor,
                basemap = OfflineBasemapOption.OPENTOPO_HIKING,
                minZoom = 10,
                maxZoom = 14,
                onDismiss = { corridorPickerVisible = false },
                onConfirm = { bounds, _, chosenBasemap ->
                    onDownloadOfflineMap(
                        OfflineDownloadRequest(
                            name = "${detail.trackName}_沿线",
                            centerLat = bounds.centerLat,
                            centerLon = bounds.centerLon,
                            radiusKm = bounds.approxRadiusKm(),
                            minZoom = 10,
                            maxZoom = 14.coerceAtMost(chosenBasemap.maxSupportedZoom),
                            basemap = chosenBasemap,
                            customBounds = bounds,
                        )
                    )
                    corridorPickerVisible = false
                },
            )
        }
    }
}


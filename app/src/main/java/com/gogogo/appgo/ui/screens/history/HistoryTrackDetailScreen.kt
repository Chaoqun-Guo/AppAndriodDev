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
    onUseAsReverseReference: (() -> Unit)? = null,
    onNavigateToStart: (() -> Unit)? = null,
    onDownloadOfflineMap: (OfflineDownloadRequest) -> Unit,
    onShare: () -> Unit,
    onCleanTrack: () -> Unit,
    onTrimTrack: (Float, Float) -> Unit,
    onSharePoster: () -> Unit,
    onExport: () -> Unit,
    onExportKml: () -> Unit,
    onExportCsv: () -> Unit = {},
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
    var splitDialogVisible by remember { mutableStateOf(false) }
    var reportDialogVisible by remember { mutableStateOf(false) }
    val reverseScope = androidx.compose.runtime.rememberCoroutineScope()
    val reverseCtx = LocalContext.current
    val reverseRes = androidx.compose.ui.platform.LocalResources.current
    var trimRange by remember(detail.fileName) { mutableStateOf(0f..1f) }
    var selectedBasemap by rememberSaveable { mutableStateOf(TrackMapBasemap.OPENTOPO_HIKING) }
    var moreStatsExpanded by rememberSaveable { mutableStateOf(false) }
    var hikePlanExpanded by rememberSaveable { mutableStateOf(false) }
    var checkpointExpanded by rememberSaveable { mutableStateOf(false) }
    var hrZonesExpanded by rememberSaveable { mutableStateOf(false) }
    var gradeExpanded by rememberSaveable { mutableStateOf(false) }
    var elevationExpanded by rememberSaveable { mutableStateOf(false) }
    var splitsExpanded by rememberSaveable { mutableStateOf(false) }
    var waypointsExpanded by rememberSaveable { mutableStateOf(false) }
    var departureWindowExpanded by rememberSaveable { mutableStateOf(false) }
    var corridorPickerVisible by remember { mutableStateOf(false) }
    var cursorProgress by remember { mutableFloatStateOf(0f) }
    var cursorActive by remember { mutableStateOf(false) }
    var isReplaying by remember { mutableStateOf(false) }
    var replaySpeed by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(2) }
    val availableColorModes = remember(detail.points) {
        com.gogogo.appgo.domain.navigation.TrackColorGrader.availableModes(detail.points)
    }
    var selectedColorMode by rememberSaveable(detail.fileName) {
        mutableStateOf(
            if (com.gogogo.appgo.domain.navigation.TrackColorMode.ELEVATION in availableColorModes) {
                com.gogogo.appgo.domain.navigation.TrackColorMode.ELEVATION
            } else {
                com.gogogo.appgo.domain.navigation.TrackColorMode.SOLID
            }
        )
    }
    val activeColorMode = if (selectedColorMode in availableColorModes) {
        selectedColorMode
    } else com.gogogo.appgo.domain.navigation.TrackColorMode.SOLID
    val maxHrBpm = (220 - userAge).coerceIn(140, 210)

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
                        trackColorMode = activeColorMode,
                        segmentBreakIndices = detail.segmentBreakIndices,
                        highlightPoint = highlightEntry?.point,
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
                        trackColorMode = activeColorMode,
                        maxHrBpm = maxHrBpm,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }
                com.gogogo.appgo.ui.screens.history.TrackColorModeBar(
                    points = detail.points,
                    selectedMode = activeColorMode,
                    onSelectMode = { selectedColorMode = it },
                    unitSystem = unitSystem,
                    modifier = Modifier.fillMaxWidth(),
                )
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

        com.gogogo.appgo.ui.screens.history.DepartureWindowCard(
            distanceMeters = detail.totalDistanceMeters,
            elevationGainMeters = detail.elevationGainMeters,
            minElevationMeters = detail.minElevationMeters,
            maxElevationMeters = detail.maxElevationMeters,
            ambientTempC = ambientTempC,
            sunsetTimeText = sunsetTimeText,
            unitSystem = unitSystem,
            expanded = departureWindowExpanded,
            onToggleExpanded = { departureWindowExpanded = !departureWindowExpanded },
        )

        com.gogogo.appgo.ui.screens.history.RouteCheckpointCard(
            detail = detail,
            unitSystem = unitSystem,
            ambientTempC = ambientTempC,
            sunsetTimeText = sunsetTimeText,
            expanded = checkpointExpanded,
            onToggle = { checkpointExpanded = !checkpointExpanded },
            onJumpToPointIndex = { idx ->
                isReplaying = false
                cursorProgress = if (detail.points.size > 1) idx.toFloat() / detail.points.lastIndex.toFloat() else 0f
                cursorActive = true
            },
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
                onScrubFraction = { frac ->
                    isReplaying = false
                    cursorProgress = frac
                    cursorActive = true
                },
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
            com.gogogo.appgo.ui.screens.history.HistoryWaypointsDrawer(
                waypoints = detail.waypoints,
                unitSystem = unitSystem,
                expanded = waypointsExpanded,
                onToggleExpanded = { waypointsExpanded = !waypointsExpanded },
                onUpdateWaypoint = onUpdateWaypoint,
                onDeleteWaypoint = onDeleteWaypoint,
            )
        }

        // One-tap trail corridor offline map download, cleaner & action buttons
        com.gogogo.appgo.ui.screens.history.HistoryDetailActionsSection(
            detail = detail,
            cleanPreview = cleanPreview,
            offlineMapStatus = offlineMapStatus,
            scope = reverseScope,
            onOpenCorridorPicker = { corridorPickerVisible = true },
            onOpenConfirmClean = { confirmCleanVisible = true },
            onOpenDemDialog = { demDialogVisible = true },
            onUseAsReference = onUseAsReference,
            onUseAsReverseReference = onUseAsReverseReference,
            onNavigateToStart = onNavigateToStart,
            onResume = onResume,
            onShare = onShare,
            onExport = onExport,
            onExportKml = onExportKml,
            onExportCsv = onExportCsv,
            onOpenTrim = {
                trimRange = 0f..1f
                trimDialogVisible = true
            },
            onOpenSplit = { splitDialogVisible = true },
            onSharePoster = onSharePoster,
            onOpenReport = { reportDialogVisible = true },
            onTrackMutated = onDemCalibrated,
        )
    }

    if (trimDialogVisible) {
        com.gogogo.appgo.ui.screens.history.TrimTrackDialog(
            detail = detail,
            initialRange = trimRange,
            onDismiss = { trimDialogVisible = false },
            onConfirm = { start, end ->
                trimRange = start..end
                trimDialogVisible = false
                onTrimTrack(start, end)
            },
        )
    }

    if (splitDialogVisible) {
        com.gogogo.appgo.ui.screens.history.TrackSplitDialog(
            detail = detail,
            unitSystem = unitSystem,
            onDismiss = { splitDialogVisible = false },
            onConfirm = { split ->
                splitDialogVisible = false
                reverseScope.launch {
                    val repo = com.gogogo.appgo.data.GpsLogRepositoryProvider.get(reverseCtx)
                    val base = detail.fileName.removeSuffix(".gpx")
                    val titleBase = detail.trackName.ifBlank { base }
                    val s1 = reverseRes.getString(R.string.split_suffix_1)
                    val s2 = reverseRes.getString(R.string.split_suffix_2)
                    val r1 = repo.saveTrackAsNewFile("${base}_$s1", "$titleBase ($s1)", split.first.points, split.first.waypoints)
                    val r2 = repo.saveTrackAsNewFile("${base}_$s2", "$titleBase ($s2)", split.second.points, split.second.waypoints)
                    if (r1.isSuccess && r2.isSuccess) {
                        android.widget.Toast.makeText(
                            reverseCtx,
                            reverseRes.getString(R.string.split_saved_toast, r1.getOrNull() ?: "", r2.getOrNull() ?: ""),
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                        onDemCalibrated()
                    } else {
                        val msg = r1.exceptionOrNull()?.message ?: r2.exceptionOrNull()?.message ?: "Split failed"
                        android.widget.Toast.makeText(reverseCtx, msg, android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    if (confirmCleanVisible) {
        com.gogogo.appgo.ui.screens.history.ConfirmCleanTrackDialog(
            detail = detail,
            cleanPreview = cleanPreview,
            unitSystem = unitSystem,
            onDismiss = { confirmCleanVisible = false },
            onConfirm = {
                confirmCleanVisible = false
                onCleanTrack()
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
        com.gogogo.appgo.ui.screens.history.TripReportDialog(
            detail = detail,
            unitSystem = unitSystem,
            onDismiss = { reportDialogVisible = false },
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
                            name = reverseRes.getString(R.string.det_corridor_suffix, detail.trackName),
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


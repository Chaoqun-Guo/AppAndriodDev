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
import com.gogogo.appgo.ui.theme.AppRadii
import com.gogogo.appgo.ui.common.MapLibreTrackView
import com.gogogo.appgo.ui.common.OfflineMapPickerDialog
import com.gogogo.appgo.ui.theme.appSemanticColors
import com.gogogo.appgo.ui.common.TrackMapBasemap
import com.gogogo.appgo.ui.common.formatDateTime
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.common.formatDuration
import com.gogogo.appgo.ui.common.formatPace
import kotlin.math.cos
import kotlin.math.roundToInt

@Composable
fun RecordingScreen(
    modifier: Modifier,
    uiState: AppUiState,
    onRefreshFiles: () -> Unit,
    onSelectFile: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onCloseDetail: () -> Unit,
    onResumeFile: (String) -> Unit,
    onUseAsReferenceRoute: (String) -> Unit,
    onDownloadTrailOfflineMap: (OfflineDownloadRequest) -> Unit,
    onRenameFile: (String, String) -> Unit,
    onShareFile: (String) -> Unit,
    onCleanTrack: (String) -> Unit,
    onTrimTrack: (String, Float, Float) -> Unit,
    onMergeTracks: (List<String>, String) -> Unit,
    onSharePoster: (GpxTrackDetail) -> Unit,
    onExportFile: (String) -> Unit,
    onExportFileToUri: (String, Uri) -> Unit,
    onDeleteFile: (String) -> Unit,
    onBatchDeleteFiles: (List<String>) -> Unit = { list -> list.forEach(onDeleteFile) },
    hiddenFileNames: Set<String> = emptySet(),
    onImportPathChange: (String) -> Unit,
    onImportFile: (Boolean) -> Unit,
    onImportFileFromUri: (Uri, Boolean) -> Unit,
) {
    var expandedFileName by rememberSaveable { mutableStateOf<String?>(null) }
    var importDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var statsDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var statsPeriodMode by rememberSaveable { mutableStateOf("WEEK") }
    var statsMetricMode by rememberSaveable { mutableStateOf("DIST") }
    var convertGcj02ToWgs84 by rememberSaveable { mutableStateOf(false) }
    var showPathImport by remember { mutableStateOf(false) }
    var mergeDialogVisible by remember { mutableStateOf(false) }
    var mergeSelectedNames by remember { mutableStateOf(setOf<String>()) }
    var mergeOutputName by remember { mutableStateOf("") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var sortMode by rememberSaveable { mutableStateOf("DATE") }
    var pendingExportFile by remember { mutableStateOf<String?>(null) }
    var pendingDeleteFile by remember { mutableStateOf<String?>(null) }
    var multiSelectMode by rememberSaveable { mutableStateOf(false) }
    var batchSelectedNames by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingBatchDeleteVisible by remember { mutableStateOf(false) }
    var pendingRenameFile by remember { mutableStateOf<String?>(null) }
    var renameDialogInput by remember { mutableStateOf("") }

    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportFileFromUri(uri, convertGcj02ToWgs84)
    }

    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var kmlStatusNotice by remember { mutableStateOf("") }

    val exportDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/gpx+xml"),
    ) { uri ->
        val fileName = pendingExportFile
        pendingExportFile = null
        if (uri != null && fileName != null) {
            onExportFileToUri(fileName, uri)
        }
    }

    val exportKmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.google-earth.kml+xml"),
    ) { uri ->
        val detail = uiState.gpsLogDetail
        if (uri != null && detail != null) {
            runCatching {
                val kmlBytes = KmlExporter.toKml(detail).toByteArray(Charsets.UTF_8)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(kmlBytes)
                    out.flush()
                } ?: error("无法写入 KML 文件")
            }.onSuccess {
                kmlStatusNotice = "已导出 KML：${detail.trackName}.kml"
            }.onFailure { err ->
                kmlStatusNotice = "导出 KML 失败：${err.message ?: "未知错误"}"
            }
        }
    }

    val activeDetail = uiState.gpsLogDetail
    if (activeDetail != null) {
        GpxTrackDetailView(
            modifier = modifier,
            detail = activeDetail,
            offlineMapStatus = if (kmlStatusNotice.isNotBlank()) kmlStatusNotice else uiState.offlineMapStatus,
            onBack = {
                kmlStatusNotice = ""
                onCloseDetail()
            },
            onResume = { onResumeFile(activeDetail.fileName) },
            onUseAsReference = { onUseAsReferenceRoute(activeDetail.fileName) },
            onDownloadOfflineMap = onDownloadTrailOfflineMap,
            onShare = { onShareFile(activeDetail.fileName) },
            onCleanTrack = { onCleanTrack(activeDetail.fileName) },
            onTrimTrack = { startFrac, endFrac -> onTrimTrack(activeDetail.fileName, startFrac, endFrac) },
            onSharePoster = { onSharePoster(activeDetail) },
            onExport = {
                pendingExportFile = activeDetail.fileName
                exportDocumentLauncher.launch(activeDetail.fileName)
            },
            onExportKml = {
                val kmlName = activeDetail.fileName.removeSuffix(".gpx") + ".kml"
                exportKmlLauncher.launch(kmlName)
            },
        )
        return
    }

    val visibleFiles = remember(uiState.gpsLogFiles, hiddenFileNames) {
        uiState.gpsLogFiles.filterNot { it.name in hiddenFileNames }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.nav_history), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        stringResource(R.string.history_file_count, visibleFiles.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (uiState.gpsLogDetailLoading) {
                    CircularProgressIndicator(modifier = Modifier.padding(end = 4.dp))
                }
                OutlinedButton(
                    onClick = onRefreshFiles,
                    shape = RoundedCornerShape(AppRadii.Control),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) { Text(stringResource(R.string.action_refresh), style = MaterialTheme.typography.labelLarge) }
            }
        }

        // History Totals Overview Card
        if (visibleFiles.isNotEmpty()) {
            val totalDist = visibleFiles.sumOf { it.totalDistanceMeters }
            val totalGain = visibleFiles.sumOf { it.totalElevationGainMeters }
            val totalDur = visibleFiles.sumOf { it.durationSeconds }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricItem(Modifier.weight(1f), stringResource(R.string.history_stat_count), stringResource(R.string.history_stat_count_val, visibleFiles.size))
                    MetricItem(Modifier.weight(1f), stringResource(R.string.history_stat_dist), formatDistance(totalDist))
                    MetricItem(Modifier.weight(1f), stringResource(R.string.history_stat_gain), "${totalGain.roundToInt()} m")
                    MetricItem(Modifier.weight(1f), stringResource(R.string.history_stat_dur), if (totalDur > 0L) formatDuration(totalDur) else "--")
                }
            }

            // Collapsible Weekly / Monthly Activity Trend Chart
            val trendBuckets = remember(visibleFiles, statsPeriodMode) {
                if (statsPeriodMode == "MONTH") {
                    ActivityStatsAggregator.aggregateMonthly(visibleFiles)
                } else {
                    ActivityStatsAggregator.aggregateWeekly(visibleFiles)
                }
            }
            CollapsibleSectionCard(
                title = stringResource(R.string.history_trend_title),
                subtitle = stringResource(if (statsPeriodMode == "MONTH") R.string.history_trend_6m else R.string.history_trend_6w),
                expanded = statsDrawerExpanded,
                onToggle = { statsDrawerExpanded = !statsDrawerExpanded },
            ) {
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
                        listOf("DIST" to "里程", "GAIN" to "爬升").forEach { (k, label) ->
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
            }
        }

        // DRAWER: 导入轨迹文件（支持 GPX / KML / GeoJSON，可选 GCJ-02 纠偏）
        CollapsibleSectionCard(
            title = stringResource(R.string.history_import_title),
            subtitle = stringResource(R.string.history_import_subtitle),
            expanded = importDrawerExpanded,
            onToggle = { importDrawerExpanded = !importDrawerExpanded },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.history_import_gcj02_title), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        stringResource(R.string.history_import_gcj02_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = convertGcj02ToWgs84,
                    onCheckedChange = { convertGcj02ToWgs84 = it },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { importDocumentLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.history_import_pick_file))
                }
                OutlinedButton(onClick = { showPathImport = !showPathImport }) {
                    Text(stringResource(if (showPathImport) R.string.history_import_hide_path else R.string.history_import_show_path))
                }
            }
            if (showPathImport) {
                OutlinedTextField(
                    value = uiState.gpsLogImportPath,
                    onValueChange = onImportPathChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("本地路径") },
                    placeholder = { Text("/sdcard/Download/route.gpx") },
                )
                OutlinedButton(
                    onClick = { onImportFile(convertGcj02ToWgs84) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.history_import_by_path))
                }
            }
        }

        if (uiState.gpsLogStatus.isNotBlank()) {
            Text(
                uiState.gpsLogStatus,
                style = MaterialTheme.typography.bodySmall,
                color = if (uiState.gpsLogStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        }

        val displayedFiles = remember(visibleFiles, searchQuery, sortMode) {
            val q = searchQuery.trim().lowercase()
            val filtered = if (q.isBlank()) visibleFiles else {
                visibleFiles.filter {
                    it.name.lowercase().contains(q) || it.locationLabel.lowercase().contains(q)
                }
            }
            when (sortMode) {
                "DIST" -> filtered.sortedByDescending { it.totalDistanceMeters }
                "GAIN" -> filtered.sortedByDescending { it.totalElevationGainMeters }
                else -> filtered.sortedByDescending { it.createdAtMillis }
            }
        }

        // Search & Sort / Batch Multi-Select Action Bar
        if (visibleFiles.isNotEmpty()) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(AppRadii.MD),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                leadingIcon = { Text("🔎", style = MaterialTheme.typography.bodyMedium) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        Text(
                            "✕",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { searchQuery = "" }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                } else null,
                placeholder = { Text(stringResource(R.string.history_search_placeholder)) },
            )
            if (multiSelectMode) {
                val selectedCount = batchSelectedNames.count { name -> displayedFiles.any { it.name == name } }
                val allSelected = displayedFiles.isNotEmpty() && selectedCount == displayedFiles.size
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AppRadii.MD),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "已选 $selectedCount 项",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        AssistChip(
                            onClick = {
                                batchSelectedNames = if (allSelected) emptySet()
                                else displayedFiles.map { it.name }.toSet()
                            },
                            label = { Text(if (allSelected) stringResource(R.string.history_clear_selection) else stringResource(R.string.history_select_all)) },
                        )
                        AssistChip(
                            enabled = selectedCount >= 2,
                            onClick = {
                                mergeSelectedNames = batchSelectedNames
                                mergeOutputName = "合并_${java.time.LocalDate.now().toString().replace("-", "")}"
                                mergeDialogVisible = true
                            },
                            label = { Text("合并($selectedCount)") },
                        )
                        AssistChip(
                            enabled = selectedCount >= 1,
                            onClick = { pendingBatchDeleteVisible = true },
                            label = {
                                Text(
                                    "删除($selectedCount)",
                                    color = if (selectedCount >= 1) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            border = if (selectedCount >= 1) BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
                            else AssistChipDefaults.assistChipBorder(enabled = false),
                        )
                        AssistChip(
                            onClick = {
                                multiSelectMode = false
                                batchSelectedNames = emptySet()
                            },
                            label = { Text(stringResource(R.string.history_done)) },
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val sorts = listOf(
                        "DATE" to stringResource(R.string.history_sort_latest),
                        "DIST" to stringResource(R.string.history_sort_distance),
                        "GAIN" to stringResource(R.string.history_sort_gain),
                    )
                    sorts.forEach { (key, label) ->
                        AssistChip(
                            onClick = { sortMode = key },
                            label = { Text(label) },
                            border = if (sortMode == key) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            else AssistChipDefaults.assistChipBorder(enabled = true),
                        )
                    }
                    if (visibleFiles.size >= 2) {
                        AssistChip(
                            onClick = {
                                mergeSelectedNames = emptySet()
                                mergeOutputName = "合并_${java.time.LocalDate.now().toString().replace("-", "")}"
                                mergeDialogVisible = true
                            },
                            label = { Text(stringResource(R.string.history_merge_btn)) },
                            border = AssistChipDefaults.assistChipBorder(enabled = true),
                        )
                    }
                    AssistChip(
                        onClick = {
                            expandedFileName = null
                            batchSelectedNames = emptySet()
                            multiSelectMode = true
                        },
                        label = { Text(stringResource(R.string.history_multiselect)) },
                        border = AssistChipDefaults.assistChipBorder(enabled = true),
                    )
                }
            }
        }

        // Clean expandable file list
        if (displayedFiles.isEmpty()) {
            if (searchQuery.isNotBlank()) {
                AppEmptyState(
                    iconSymbol = "🔎",
                    title = "未找到匹配轨迹",
                    description = "没有名称或地点包含「$searchQuery」的历史记录。",
                    actionLabel = "清除搜索",
                    onAction = { searchQuery = "" },
                )
            } else {
                AppEmptyState(
                    iconSymbol = "🥾",
                    title = "暂无 GPX 历史文件",
                    description = "前往「记录」开始录制，或展开上方「导入轨迹文件」。",
                    actionLabel = "刷新列表",
                    onAction = onRefreshFiles,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(displayedFiles, key = { it.name }) { item ->
                    val isExpanded = !multiSelectMode && expandedFileName == item.name
                    val isSelected = item.name in batchSelectedNames
                    val sem = appSemanticColors()
                    val accentColor = when {
                        item.totalDistanceMeters >= 10_000.0 -> sem.safe
                        item.totalDistanceMeters >= 3_000.0 -> sem.cool
                        else -> sem.neutral
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (multiSelectMode && isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            },
                        ),
                        border = if (multiSelectMode && isSelected) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary) else null,
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (multiSelectMode) {
                                            batchSelectedNames = if (isSelected) batchSelectedNames - item.name else batchSelectedNames + item.name
                                        } else {
                                            expandedFileName = if (isExpanded) null else item.name
                                            onSelectFile(item.name)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (multiSelectMode) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            batchSelectedNames = if (checked) batchSelectedNames + item.name else batchSelectedNames - item.name
                                        },
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(accentColor),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        item.name.removeSuffix(".gpx"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                    val cleanLocLabel = item.locationLabel
                                        .split(Regex("\\s+"))
                                        .filter { it.isNotBlank() }
                                        .distinct()
                                        .joinToString(" ")
                                    Text(
                                        text = if (cleanLocLabel.isNotBlank()) {
                                            "📍 $cleanLocLabel"
                                        } else {
                                            "📍 暂无位置信息（空轨迹）"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (item.locationLabel.isNotBlank()) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (item.totalDistanceMeters > 10.0) {
                                            Surface(shape = RoundedCornerShape(6.dp), color = accentColor.copy(alpha = 0.14f)) {
                                                Text(
                                                    formatDistance(item.totalDistanceMeters),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = accentColor,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                        if (item.totalElevationGainMeters >= 1.0) {
                                            Text(
                                                "↑${item.totalElevationGainMeters.roundToInt()}m",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (item.durationSeconds > 0L) {
                                            Text(
                                                formatDuration(item.durationSeconds),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Text(
                                        "${formatDateTime(item.createdAtMillis)} · ${formatFileSize(item.sizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (!multiSelectMode) {
                                    OutlinedButton(
                                        onClick = { onOpenDetail(item.name) },
                                        shape = RoundedCornerShape(AppRadii.Control),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    ) {
                                        Text(stringResource(R.string.action_preview), style = MaterialTheme.typography.labelLarge)
                                    }
                                    Text(
                                        text = if (isExpanded) "▾" else "▸",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }

                            AnimatedVisibility(visible = isExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    val compact = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f),
                                            contentPadding = compact,
                                            onClick = { onResumeFile(item.name) },
                                        ) { Text(stringResource(R.string.action_resume), maxLines = 1) }
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f),
                                            contentPadding = compact,
                                            onClick = { onUseAsReferenceRoute(item.name) },
                                        ) { Text(stringResource(R.string.action_set_ref), maxLines = 1) }
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f),
                                            contentPadding = compact,
                                            onClick = {
                                                renameDialogInput = item.name.removeSuffix(".gpx")
                                                pendingRenameFile = item.name
                                            },
                                        ) { Text(stringResource(R.string.action_rename), maxLines = 1) }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f),
                                            contentPadding = compact,
                                            onClick = { onShareFile(item.name) },
                                        ) { Text(stringResource(R.string.action_share), maxLines = 1) }
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f),
                                            contentPadding = compact,
                                            onClick = {
                                                pendingExportFile = item.name
                                                exportDocumentLauncher.launch(item.name)
                                            },
                                        ) { Text(stringResource(R.string.action_export), maxLines = 1) }
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f),
                                            contentPadding = compact,
                                            onClick = { pendingDeleteFile = item.name },
                                        ) {
                                            Text(
                                                stringResource(R.string.action_delete),
                                                color = MaterialTheme.colorScheme.error,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingRenameFile?.let { fileName ->
        AlertDialog(
            onDismissRequest = { pendingRenameFile = null },
            title = { Text(stringResource(R.string.history_rename_title)) },
            text = {
                OutlinedTextField(
                    value = renameDialogInput,
                    onValueChange = { renameDialogInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.history_rename_label)) },
                )
            },
            confirmButton = {
                Button(
                    enabled = renameDialogInput.isNotBlank(),
                    onClick = {
                        val target = renameDialogInput.trim()
                        pendingRenameFile = null
                        expandedFileName = null
                        onRenameFile(fileName, target)
                    },
                ) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingRenameFile = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (pendingBatchDeleteVisible) {
        val toDelete = batchSelectedNames.filter { name -> visibleFiles.any { it.name == name } }
        AlertDialog(
            onDismissRequest = { pendingBatchDeleteVisible = false },
            title = { Text("批量删除轨迹") },
            text = { Text("确定要删除选中的 ${toDelete.size} 条 GPX 轨迹吗？删除后可在底部提示条点击「撤销」。") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingBatchDeleteVisible = false
                        multiSelectMode = false
                        batchSelectedNames = emptySet()
                        expandedFileName = null
                        onBatchDeleteFiles(toDelete)
                    },
                ) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingBatchDeleteVisible = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    pendingDeleteFile?.let { fileName ->
        AlertDialog(
            onDismissRequest = { pendingDeleteFile = null },
            title = { Text(stringResource(R.string.history_delete_title)) },
            text = { Text("确定要删除 GPX 文件「$fileName」吗？删除后可在底部提示条点击「撤销」。") },
            confirmButton = {
                Button(
                    onClick = {
                        if (expandedFileName == fileName) expandedFileName = null
                        pendingDeleteFile = null
                        onDeleteFile(fileName)
                    },
                ) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingDeleteFile = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (mergeDialogVisible) {
        AlertDialog(
            onDismissRequest = { mergeDialogVisible = false },
            title = { Text("合并多条 GPX 轨迹") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = mergeOutputName,
                        onValueChange = { mergeOutputName = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("新轨迹名称（不含 .gpx）") },
                    )
                    Text(
                        "勾选至少 2 条轨迹（自动按时间排序并去重航点）：",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        uiState.gpsLogFiles.forEach { file ->
                            val checked = mergeSelectedNames.contains(file.name)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        mergeSelectedNames = if (checked) {
                                            mergeSelectedNames - file.name
                                        } else {
                                            mergeSelectedNames + file.name
                                        }
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { next ->
                                        mergeSelectedNames = if (next) {
                                            mergeSelectedNames + file.name
                                        } else {
                                            mergeSelectedNames - file.name
                                        }
                                    },
                                )
                                Text(
                                    file.name.removeSuffix(".gpx"),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = mergeSelectedNames.size >= 2,
                    onClick = {
                        val chosen = mergeSelectedNames.toList()
                        val outName = mergeOutputName.trim()
                        mergeDialogVisible = false
                        onMergeTracks(chosen, outName)
                    },
                ) { Text("合并（${mergeSelectedNames.size}）") }
            },
            dismissButton = {
                OutlinedButton(onClick = { mergeDialogVisible = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun GpxTrackDetailView(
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
) {
    val cleanPreview = remember(detail.points) { TrackCleaner.clean(detail.points) }
    var confirmCleanVisible by remember { mutableStateOf(false) }
    var trimDialogVisible by remember { mutableStateOf(false) }
    var trimRange by remember(detail.fileName) { mutableStateOf(0f..1f) }
    var selectedBasemap by rememberSaveable { mutableStateOf(TrackMapBasemap.OPENTOPO_HIKING) }
    var moreStatsExpanded by rememberSaveable { mutableStateOf(false) }
    var elevationExpanded by rememberSaveable { mutableStateOf(false) }
    var splitsExpanded by rememberSaveable { mutableStateOf(false) }
    var waypointsExpanded by rememberSaveable { mutableStateOf(false) }
    var corridorPickerVisible by remember { mutableStateOf(false) }
    var cursorProgress by remember { mutableFloatStateOf(0f) }
    var cursorActive by remember { mutableStateOf(false) }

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
            OutlinedButton(onClick = onBack) { Text("返回") }
        }

        // Core Hero Metrics
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetricItem(Modifier.weight(1f), "总距离", formatDistance(detail.totalDistanceMeters))
                MetricItem(Modifier.weight(1f), "时长", if (detail.durationSeconds > 0) formatDuration(detail.durationSeconds) else "--")
                MetricItem(Modifier.weight(1f), "爬升", "${detail.elevationGainMeters.roundToInt()} m")
                MetricItem(Modifier.weight(1f), "点数", "${detail.points.size}")
            }
        }

        // Track Map Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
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
                            label = { Text(basemap.label) },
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }
                Text(
                    "绿点：起点 · 红点：终点 · ${selectedBasemap.attribution}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // DRAWER: 更多统计数据
        CollapsibleSectionCard(
            title = "更多统计指标",
            subtitle = "配速 ${detail.averagePaceSecondsPerKm?.let { formatPace(it) } ?: "--"} · 下降 ${detail.elevationLossMeters.roundToInt()} m",
            expanded = moreStatsExpanded,
            onToggle = { moreStatsExpanded = !moreStatsExpanded },
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricItem(Modifier.weight(1f), "平均速度", detail.averageSpeedMps?.let { "${"%.2f".format(it)} m/s" } ?: "--")
                MetricItem(Modifier.weight(1f), "最高速度", detail.maxSpeedMps?.let { "${"%.2f".format(it)} m/s" } ?: "--")
                MetricItem(Modifier.weight(1f), "累计下降", "${detail.elevationLossMeters.roundToInt()} m")
            }
            val naismithText = GpxAnalytics.estimateNaismithSeconds(
                detail.totalDistanceMeters,
                detail.elevationGainMeters,
            )?.let { GpxAnalytics.formatCompactDuration(it) } ?: "--"
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricItem(
                    Modifier.weight(1f),
                    "海拔范围",
                    if (detail.minElevationMeters != null && detail.maxElevationMeters != null) {
                        "${detail.minElevationMeters.roundToInt()}~${detail.maxElevationMeters.roundToInt()} m"
                    } else "--",
                )
                MetricItem(Modifier.weight(1f), "预估徒步", naismithText)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricItem(
                    Modifier.weight(1f),
                    "开始时间",
                    detail.startTimeMillis?.let { formatDateTime(it) } ?: "--",
                )
            }
        }

        // DRAWER: 分公里配速表
        if (kmSplits.isNotEmpty()) {
            CollapsibleSectionCard(
                title = "分公里配速表",
                subtitle = "共 ${kmSplits.size} 段（拖动海拔游标可联动地图）",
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
                                    "第 ${split.splitIndex} 段（${"%.2f".format(split.distanceMeters / 1000.0)} km）",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "${split.paceSecondsPerKm?.let { formatPace(it) } ?: "--"} · ↑${split.elevationGainMeters.roundToInt()}m",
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
                    append("${detail.minElevationMeters.roundToInt()} m ~ ${detail.maxElevationMeters.roundToInt()} m")
                } else {
                    append("暂无海拔数据")
                }
                if (hasHrOverlay) {
                    append(" · ♥ 均 ${hrValues.average().roundToInt()} / 峰 ${hrValues.max()} bpm")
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
                        "游标：${formatDistance(highlightEntry.cumulativeDistanceMeters)}" +
                            (highlightEntry.point.altitudeMeters?.let { " · 海拔 ${it.roundToInt()}m" } ?: "") +
                            (highlightEntry.point.heartRateBpm?.let { " · ♥ ${it}bpm" } ?: "") +
                            (highlightEntry.point.speedMps?.let { " · ${"%.2f".format(it)}m/s" } ?: ""),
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
                    "心率区间分布",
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
            CollapsibleSectionCard(
                title = "航点标记清单",
                subtitle = "共 ${detail.waypoints.size} 个航点",
                expanded = waypointsExpanded,
                onToggle = { waypointsExpanded = !waypointsExpanded },
            ) {
                detail.waypoints.forEach { wpt ->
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
                                    Text("${it.roundToInt()} m", style = MaterialTheme.typography.labelSmall)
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
                                if (photoFile != null) {
                                    OutlinedButton(
                                        onClick = { previewPhotoFile = wpt.name to photoFile },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Text("查看照片", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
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
                            Text("航点照片 · $title", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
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
                                Text("无法解码该照片文件", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                            OutlinedButton(onClick = { previewPhotoFile = null }, modifier = Modifier.fillMaxWidth()) {
                                Text("关闭")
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
            if (cleanPreview.totalRemoved > 0) {
                OutlinedButton(
                    onClick = { confirmCleanVisible = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "检测到 ${cleanPreview.removedSpikes} 个飞点 / ${cleanPreview.removedDuplicates} 个重复点 · 一键清理",
                        color = appSemanticColors().warn,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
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
            shape = RoundedCornerShape(14.dp),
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
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    trimRange = 0f..1f
                    trimDialogVisible = true
                },
                enabled = detail.points.size >= 4,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.history_trim_btn), maxLines = 1)
            }
            OutlinedButton(
                onClick = onSharePoster,
                enabled = detail.points.size >= 2,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.history_poster_btn), maxLines = 1)
            }
        }
    }

    if (trimDialogVisible) {
        val startIdx = (trimRange.start * detail.points.lastIndex).toInt().coerceIn(0, detail.points.lastIndex)
        val endIdx = (trimRange.endInclusive * detail.points.lastIndex).toInt().coerceIn(startIdx + 1, detail.points.lastIndex)
        val keptCount = (endIdx - startIdx + 1).coerceAtLeast(2)
        AlertDialog(
            onDismissRequest = { trimDialogVisible = false },
            title = { Text("裁剪轨迹（保存为副本）") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "保留区间：${(trimRange.start * 100).roundToInt()}% ~ ${(trimRange.endInclusive * 100).roundToInt()}%（$keptCount / ${detail.points.size} 点）",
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
                        "原文件不会被修改，将生成「${detail.fileName.removeSuffix(".gpx")}_裁剪.gpx」。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    trimDialogVisible = false
                    onTrimTrack(trimRange.start, trimRange.endInclusive)
                }) { Text("保存裁剪副本") }
            },
            dismissButton = {
                OutlinedButton(onClick = { trimDialogVisible = false }) { Text("取消") }
            },
        )
    }

    if (confirmCleanVisible) {
        AlertDialog(
            onDismissRequest = { confirmCleanVisible = false },
            title = { Text("确认清理异常轨迹点") },
            text = {
                Text(
                    "将移除 ${cleanPreview.removedSpikes} 个异常飞点（速度 > 35m/s）与 ${cleanPreview.removedDuplicates} 个静止重复点，保留 ${cleanPreview.cleanedPoints.size} 个有效点及全部航点。操作将原子覆盖当前 GPX 文件。",
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirmCleanVisible = false
                    onCleanTrack()
                }) { Text("立即清理") }
            },
            dismissButton = {
                OutlinedButton(onClick = { confirmCleanVisible = false }) { Text("取消") }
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

private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "${"%.1f".format(bytes / (1024.0 * 1024.0))} MB"
    bytes >= 1024 -> "${"%.1f".format(bytes / 1024.0)} KB"
    else -> "$bytes B"
}

@Composable
private fun ActivityTrendBarChart(
    buckets: List<ActivityPeriodBucket>,
    showDistance: Boolean,
    modifier: Modifier = Modifier,
) {
    val values = buckets.map { if (showDistance) it.distanceMeters / 1000.0 else it.elevationGainMeters }
    val maxVal = values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
    val barColor = MaterialTheme.colorScheme.primary
    val chartColors = rememberAppChartColors()

    Row(
        modifier = modifier
            .height(112.dp)
            .padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        buckets.forEachIndexed { idx, bucket ->
            val v = values[idx]
            val ratio = (v / maxVal).toFloat().coerceIn(0f, 1f)
            val valText = if (v <= 0.0) "0" else if (showDistance) "${"%.1f".format(v)}" else "${v.roundToInt()}"
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    valText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (v > 0.0) barColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .height(66.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = chartColors.surface,
                    border = chartFrameBorder(chartColors),
                ) {
                    Box(contentAlignment = Alignment.BottomCenter) {
                        if (ratio > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height((66f * ratio).coerceAtLeast(4f).dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(barColor),
                            )
                        }
                    }
                }
                Text(
                    bucket.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun MetricItem(modifier: Modifier = Modifier, label: String, value: String) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun GpxTrackCanvas(
    points: List<GpsTrackPoint>,
    modifier: Modifier = Modifier,
) {
    val bgColor = MaterialTheme.colorScheme.surfaceContainer
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    if (points.size < 2) {
        Surface(modifier = modifier, color = bgColor) {
            Box(contentAlignment = Alignment.Center) {
                Text(if (points.isEmpty()) "暂无轨迹点" else "仅 1 个轨迹点，无法绘制连线")
            }
        }
        return
    }

    val sem = appSemanticColors()
    Canvas(modifier = modifier) {
        drawRect(color = bgColor, size = size)
        val gridLines = 4
        for (i in 1 until gridLines) {
            val gx = size.width * i / gridLines
            val gy = size.height * i / gridLines
            drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
            drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
        }

        val pad = 28f
        val availW = (size.width - 2 * pad).coerceAtLeast(1f)
        val availH = (size.height - 2 * pad).coerceAtLeast(1f)

        val minLat = points.minOf { it.latitude }
        val maxLat = points.maxOf { it.latitude }
        val minLon = points.minOf { it.longitude }
        val maxLon = points.maxOf { it.longitude }
        val meanLatRad = Math.toRadians((minLat + maxLat) / 2.0)
        val cosLat = cos(meanLatRad).coerceAtLeast(0.1)

        val dataW = ((maxLon - minLon) * cosLat).coerceAtLeast(1e-6)
        val dataH = (maxLat - minLat).coerceAtLeast(1e-6)
        val scale = minOf(availW / dataW.toFloat(), availH / dataH.toFloat())
        val offsetX = pad + (availW - dataW.toFloat() * scale) / 2f
        val offsetY = pad + (availH - dataH.toFloat() * scale) / 2f

        fun toOffset(p: GpsTrackPoint): Offset {
            val x = offsetX + ((p.longitude - minLon) * cosLat).toFloat() * scale
            val y = offsetY + (maxLat - p.latitude).toFloat() * scale
            return Offset(x, y)
        }

        val path = Path()
        val first = toOffset(points.first())
        path.moveTo(first.x, first.y)
        for (i in 1 until points.size) {
            val o = toOffset(points[i])
            path.lineTo(o.x, o.y)
        }
        drawPath(
            path = path,
            color = sem.trackPrimary,
            style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        drawCircle(color = sem.safe, radius = 10f, center = first)
        drawCircle(color = sem.danger, radius = 10f, center = toOffset(points.last()))
    }
}

@Composable
private fun GpxElevationChart(
    points: List<GpsTrackPoint>,
    cursorFraction: Float? = null,
    chartHeight: Dp = 148.dp,
    modifier: Modifier = Modifier,
) {
    val chartColors = rememberAppChartColors()
    val primaryColor = MaterialTheme.colorScheme.primary
    val sem = appSemanticColors()
    val hrColor = sem.danger
    val peakColor = sem.warn
    val valleyColor = sem.cool
    val textMeasurer = rememberTextMeasurer()

    val eleSeries = points.mapIndexedNotNull { idx, pt ->
        pt.altitudeMeters?.takeIf { e -> e.isFinite() }?.let { idx to it }
    }
    val hrSeries = points.mapIndexedNotNull { idx, pt ->
        pt.heartRateBpm?.takeIf { bpm -> bpm in 20..260 }?.let { idx to it }
    }
    if (eleSeries.size < 2 && hrSeries.size < 2) {
        Surface(
            modifier = modifier.height(chartHeight),
            color = chartColors.surface,
            border = chartFrameBorder(chartColors),
            shape = ChartCornerShape,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("暂无足够海拔或心率数据", color = chartColors.axisText, style = MaterialTheme.typography.labelMedium)
            }
        }
        return
    }

    val lastIndex = (points.size - 1).coerceAtLeast(1).toFloat()
    val minEle = eleSeries.minOfOrNull { it.second } ?: 0.0
    val maxEle = eleSeries.maxOfOrNull { it.second } ?: 1.0
    val eleRange = (maxEle - minEle).coerceAtLeast(1.0)
    val peakEle = eleSeries.maxByOrNull { it.second }
    val valleyEle = eleSeries.minByOrNull { it.second }
    val minHr = hrSeries.minOfOrNull { it.second } ?: 40
    val maxHr = hrSeries.maxOfOrNull { it.second } ?: 180
    val hrRange = (maxHr - minHr).coerceAtLeast(10).toFloat()

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (eleSeries.size >= 2) {
                Text(
                    "● 海拔 ${minEle.roundToInt()}~${maxEle.roundToInt()} m",
                    style = MaterialTheme.typography.labelSmall,
                    color = primaryColor,
                )
            }
            if (hrSeries.size >= 2) {
                Text(
                    "● 心率 ${minHr}~${maxHr} bpm (均 ${hrSeries.map { it.second }.average().roundToInt()})",
                    style = MaterialTheme.typography.labelSmall,
                    color = hrColor,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // Left Y-axis elevation labels
            if (eleSeries.size >= 2) {
                Column(
                    modifier = Modifier
                        .width(40.dp)
                        .height(chartHeight)
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    Text("${maxEle.roundToInt()}m", style = MaterialTheme.typography.labelSmall, color = chartColors.axisText, maxLines = 1)
                    Text("${((maxEle + minEle) / 2.0).roundToInt()}m", style = MaterialTheme.typography.labelSmall, color = chartColors.axisText.copy(alpha = 0.72f), maxLines = 1)
                    Text("${minEle.roundToInt()}m", style = MaterialTheme.typography.labelSmall, color = chartColors.axisText, maxLines = 1)
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(chartHeight),
                    shape = ChartCornerShape,
                    color = chartColors.surface,
                    border = chartFrameBorder(chartColors),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val padX = 10.dp.toPx()
                        val padTop = 14.dp.toPx()
                        val padBot = 14.dp.toPx()
                        val chartW = (size.width - 2 * padX).coerceAtLeast(1f)
                        val chartH = (size.height - padTop - padBot).coerceAtLeast(1f)

                        drawChartGrid(
                            gridColor = chartColors.grid,
                            topPad = padTop,
                            usableHeight = chartH,
                            leftPad = padX,
                            usableWidth = chartW,
                            verticalFractions = listOf(0.5f),
                        )

                        if (eleSeries.size >= 2) {
                            val linePath = Path()
                            val fillPath = Path()
                            eleSeries.forEachIndexed { i, (ptIdx, ele) ->
                                val x = padX + (ptIdx.toFloat() / lastIndex) * chartW
                                val y = padTop + (1f - ((ele - minEle) / eleRange).toFloat()) * chartH
                                if (i == 0) {
                                    linePath.moveTo(x, y)
                                    fillPath.moveTo(x, padTop + chartH)
                                    fillPath.lineTo(x, y)
                                } else {
                                    linePath.lineTo(x, y)
                                    fillPath.lineTo(x, y)
                                }
                            }
                            val lastEleX = padX + (eleSeries.last().first.toFloat() / lastIndex) * chartW
                            fillPath.lineTo(lastEleX, padTop + chartH)
                            fillPath.close()

                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(primaryColor.copy(alpha = 0.24f), primaryColor.copy(alpha = 0.02f)),
                                    startY = padTop,
                                    endY = padTop + chartH,
                                ),
                            )
                            drawPath(
                                path = linePath,
                                color = primaryColor,
                                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )

                            if (maxEle - minEle >= 1.0 && peakEle != null && valleyEle != null) {
                                val peakPt = Offset(
                                    padX + (peakEle.first.toFloat() / lastIndex) * chartW,
                                    padTop + (1f - ((peakEle.second - minEle) / eleRange).toFloat()) * chartH,
                                )
                                val valleyPt = Offset(
                                    padX + (valleyEle.first.toFloat() / lastIndex) * chartW,
                                    padTop + (1f - ((valleyEle.second - minEle) / eleRange).toFloat()) * chartH,
                                )
                                drawCircle(chartColors.dotHaloBg, radius = 4.dp.toPx(), center = peakPt)
                                drawCircle(peakColor, radius = 2.8.dp.toPx(), center = peakPt)
                                drawChartAnnotationBadge(
                                    textMeasurer = textMeasurer,
                                    text = "${peakEle.second.roundToInt()}m",
                                    anchor = peakPt,
                                    textColor = peakColor,
                                    backgroundColor = chartColors.badgeBg,
                                    placeAbove = true,
                                    verticalGapPx = 4.dp.toPx(),
                                )
                                drawCircle(chartColors.dotHaloBg, radius = 4.dp.toPx(), center = valleyPt)
                                drawCircle(valleyColor, radius = 2.8.dp.toPx(), center = valleyPt)
                                drawChartAnnotationBadge(
                                    textMeasurer = textMeasurer,
                                    text = "${valleyEle.second.roundToInt()}m",
                                    anchor = valleyPt,
                                    textColor = valleyColor,
                                    backgroundColor = chartColors.badgeBg,
                                    placeAbove = false,
                                    verticalGapPx = 4.dp.toPx(),
                                )
                            }
                        }

                        if (hrSeries.size >= 2) {
                            val hrPath = Path()
                            hrSeries.forEachIndexed { i, (ptIdx, bpm) ->
                                val x = padX + (ptIdx.toFloat() / lastIndex) * chartW
                                val y = padTop + (1f - ((bpm - minHr).toFloat() / hrRange)) * chartH
                                if (i == 0) hrPath.moveTo(x, y) else hrPath.lineTo(x, y)
                            }
                            drawPath(
                                path = hrPath,
                                color = hrColor.copy(alpha = 0.90f),
                                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }

                        if (cursorFraction != null) {
                            val frac = cursorFraction.coerceIn(0f, 1f)
                            val cx = padX + frac * chartW
                            val targetIdx = (frac * lastIndex).roundToInt().coerceIn(0, points.lastIndex)
                            drawLine(
                                color = sem.highlightAccent,
                                start = Offset(cx, padTop),
                                end = Offset(cx, padTop + chartH),
                                strokeWidth = 1.6.dp.toPx(),
                            )
                            points[targetIdx].altitudeMeters?.takeIf { it.isFinite() }?.let { ele ->
                                if (eleSeries.size >= 2) {
                                    val cy = padTop + (1f - ((ele - minEle) / eleRange).toFloat()) * chartH
                                    drawCircle(color = sem.highlightBorder, radius = 4.5.dp.toPx(), center = Offset(cx, cy))
                                    drawCircle(color = sem.highlightAccent, radius = 3.dp.toPx(), center = Offset(cx, cy))
                                }
                            }
                            points[targetIdx].heartRateBpm?.takeIf { it in 20..260 }?.let { bpm ->
                                if (hrSeries.size >= 2) {
                                    val hy = padTop + (1f - ((bpm - minHr).toFloat() / hrRange)) * chartH
                                    drawCircle(color = Color.White, radius = 4.dp.toPx(), center = Offset(cx, hy))
                                    drawCircle(color = hrColor, radius = 2.6.dp.toPx(), center = Offset(cx, hy))
                                }
                            }
                        }
                    }
                }

                // Aligned X-axis progress labels
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("起点", style = MaterialTheme.typography.labelSmall, color = chartColors.axisText)
                    Text("50%", style = MaterialTheme.typography.labelSmall, color = chartColors.axisText.copy(alpha = 0.72f))
                    Text("终点", style = MaterialTheme.typography.labelSmall, color = chartColors.axisText)
                }
            }

            // Right Y-axis heart-rate labels when HR exists
            if (hrSeries.size >= 2) {
                Column(
                    modifier = Modifier
                        .width(34.dp)
                        .height(chartHeight)
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.Start,
                ) {
                    Text("$maxHr", style = MaterialTheme.typography.labelSmall, color = hrColor, maxLines = 1)
                    Text("bpm", style = MaterialTheme.typography.labelSmall, color = hrColor.copy(alpha = 0.72f), maxLines = 1)
                    Text("$minHr", style = MaterialTheme.typography.labelSmall, color = hrColor, maxLines = 1)
                }
            }
        }
    }
}
